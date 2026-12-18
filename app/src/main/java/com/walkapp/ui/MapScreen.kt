package com.walkapp.ui

import android.annotation.SuppressLint
import android.view.MotionEvent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.PermissionController
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.walkapp.AppGraph
import com.walkapp.geo.LatLng
import com.walkapp.geo.coordsText
import com.walkapp.steps.HealthConnectSupport
import com.walkapp.walk.isEditable
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polyline

private val TAIPEI_STATION = LatLng(25.0478, 121.5170)

private fun LatLng.toGeo() = GeoPoint(lat, lon)

private data class OverlayKey(
    val points: List<LatLng>,
    val routePoints: List<LatLng>?,
    val jumpTarget: LatLng?,
    val editable: Boolean,
)

private class OverlayKeyHolder(var value: OverlayKey? = null)

@SuppressLint("ClickableViewAccessibility")
@Composable
fun MapScreen(vm: MainViewModel, permissionGranted: Boolean, onLocate: () -> Unit) {
    val context = LocalContext.current
    val points by vm.points.collectAsState()
    val jumpTarget by vm.jumpTarget.collectAsState()
    val targetAddress by vm.jumpTargetAddress.collectAsState()
    val planned by vm.plannedRoute.collectAsState()
    val planning by vm.planning.collectAsState()
    val canStart by vm.canStart.collectAsState()
    val myLocation by vm.myLocation.collectAsState()
    val locating by vm.locating.collectAsState()
    val walk by vm.repository.state.collectAsState()
    val speed by vm.repository.baseSpeed.collectAsState()
    val progress by AppGraph.dailySteps.progress.collectAsState()
    val baseAltitude by AppGraph.altitude.baseMeters.collectAsState()
    val stepsWarning by vm.repository.stepsWarning.collectAsState()
    val dailyRoute by vm.dailyRoute.collectAsState()
    val favorites by vm.favorites.collectAsState()
    val jumpHistory by vm.jumpHistory.collectAsState()
    val savedRoutes by vm.savedRoutes.collectAsState()
    val shortcutJump by vm.shortcutJump.collectAsState()
    val sharedLocation by vm.sharedLocation.collectAsState()
    val sharedLocationFailed by vm.sharedLocationFailed.collectAsState()
    val scope = rememberCoroutineScope()
    val snackbarState = remember { SnackbarHostState() }
    var follow by remember { mutableStateOf(true) }
    var showJumpDialog by remember { mutableStateOf(false) }
    var showFavoritesDialog by remember { mutableStateOf(false) }
    var showHistoryDialog by remember { mutableStateOf(false) }
    var showAltitudeDialog by remember { mutableStateOf(false) }
    var addFavoriteFor by remember { mutableStateOf<LatLng?>(null) }
    var addFavoriteName by remember { mutableStateOf("") }

    var showStepConsent by remember { mutableStateOf(false) }
    val hcPermissionLauncher = rememberLauncherForActivityResult(
        PermissionController.createRequestPermissionResultContract(),
    ) { granted ->
        if (granted.containsAll(HealthConnectSupport.PERMISSIONS)) {
            vm.repository.stepsWarning.value = null
        } else {
            vm.repository.stepsWarning.value = "未授權，步數不會寫入"
        }
        vm.start(context)
    }

    if (showStepConsent) {
        StepConsentDialog(
            onCancel = { showStepConsent = false },
            onContinue = {
                showStepConsent = false
                hcPermissionLauncher.launch(HealthConnectSupport.PERMISSIONS)
            },
        )
    }

    /** 有定位權限才執行 [action]，沒有就提示。 */
    fun withLocationPermission(action: () -> Unit) {
        if (permissionGranted) action() else scope.launch { snackbarState.showSnackbar("需要定位權限") }
    }

    LaunchedEffect(Unit) { vm.snackbar.collect { snackbarState.showSnackbar(it) } }
    LaunchedEffect(walk.error) {
        if (walk.error == "MOCK_FAILED") {
            vm.repository.state.update { it.copy(error = null) }
            scope.launch { snackbarState.showSnackbar("模擬位置失敗，已停止") }
        }
    }

    val mapView = remember {
        MapView(context).apply {
            setTileSource(TileSourceFactory.MAPNIK)
            setMultiTouchControls(true)
            controller.setZoom(17.0)
            controller.setCenter(TAIPEI_STATION.toGeo())
            setOnTouchListener { _, ev ->
                when (ev.action) {
                    MotionEvent.ACTION_DOWN -> controller.stopAnimation(false)
                    MotionEvent.ACTION_MOVE -> {
                        controller.stopAnimation(false)
                        follow = false
                        vm.onUserDraggedMap()
                    }
                }
                false
            }
        }
    }

    /** 跳到 [p]，地圖跟著過去。 */
    fun jumpTo(p: LatLng, label: String?) = withLocationPermission {
        vm.selectJumpTarget(p)
        vm.jump(context, label)
        follow = true
        mapView.controller.animateTo(p.toGeo())
    }

    LaunchedEffect(Unit) { vm.recenter.collect { mapView.controller.animateTo(it.toGeo()) } }
    LaunchedEffect(shortcutJump) {
        val j = shortcutJump ?: return@LaunchedEffect
        vm.consumeShortcutJump()
        // 冷啟動時開機定位還在跑，避免它把地圖拉回原位置
        if (permissionGranted) vm.onUserDraggedMap()
        follow = false
        vm.selectJumpTarget(j.point)
        mapView.controller.animateTo(j.point.toGeo())
    }
    LaunchedEffect(sharedLocationFailed) {
        if (!sharedLocationFailed) return@LaunchedEffect
        vm.consumeSharedLocationFailed()
        scope.launch { snackbarState.showSnackbar(SharedLocationText.FAILED) }
    }
    LaunchedEffect(sharedLocation) {
        val s = sharedLocation ?: return@LaunchedEffect
        vm.consumeSharedLocation()
        // 只選點、不跳：與點地圖相同，由使用者按「跳到這裡」才執行
        if (permissionGranted) vm.onUserDraggedMap()
        follow = false
        vm.selectJumpTarget(s.point)
        mapView.controller.animateTo(s.point.toGeo())
        scope.launch { snackbarState.showSnackbar(SharedLocationText.selected(s.label)) }
    }

    val lifecycleOwner = context as androidx.lifecycle.LifecycleOwner
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            mapView.onDetach()
        }
    }

    // 跟隨模式：目前位置更新時置中。
    LaunchedEffect(walk.current, follow) {
        val cur = walk.current
        if (follow && cur != null) mapView.controller.animateTo(cur.toGeo())
    }

    val currentMarker = remember {
        Marker(mapView).apply {
            icon = MarkerIcons.currentLocation(mapView.context)
            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
            setInfoWindow(null)
        }
    }

    // 目前位置標記：僅更新位置與顯示狀態，不重建其他圖層（避免拖曳路線點被中斷）。
    LaunchedEffect(walk.current, myLocation) {
        val cur = walk.current ?: myLocation
        if (cur != null) {
            currentMarker.position = cur.toGeo()
            if (currentMarker !in mapView.overlays) {
                mapView.overlays.add(currentMarker)
            }
        } else {
            mapView.overlays.remove(currentMarker)
        }
        mapView.invalidate()
    }

    val editable = walk.status.isEditable
    val routePoints = if (editable) {
        planned?.route?.points
    } else {
        vm.repository.pendingRoute?.points
    }
    val overlayKey = OverlayKey(points, routePoints, jumpTarget, editable)
    val lastOverlayKey = remember { OverlayKeyHolder() }

    Scaffold(snackbarHost = { SnackbarHost(snackbarState) }) { padding ->
        Box(Modifier.padding(padding)) {
            Column {
                Text(
                    "© OpenStreetMap contributors · openstreetmap.org/copyright",
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.padding(horizontal = 8.dp),
                )
                Box(Modifier.weight(1f)) {
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { mapView },
                        update = { map ->
                            if (lastOverlayKey.value != overlayKey) {
                                lastOverlayKey.value = overlayKey
                                rebuildOverlays(
                                    map = map,
                                    vm = vm,
                                    points = points,
                                    route = routePoints,
                                    jumpTarget = jumpTarget,
                                    editable = editable,
                                    currentMarker = currentMarker,
                                    current = walk.current ?: myLocation,
                                )
                            }
                        },
                    )
                    Row(
                        modifier = Modifier.align(Alignment.TopStart).padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = { showJumpDialog = true },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        ) { Text("座標") }
                        Button(
                            onClick = { showFavoritesDialog = true },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        ) { Text("★ 收藏") }
                        Button(
                            onClick = { showHistoryDialog = true },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        ) { Text("🕘 歷史") }
                    }
                    Column(
                        modifier = Modifier.align(Alignment.TopEnd).padding(12.dp),
                        horizontalAlignment = Alignment.End,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = {
                                follow = true
                                (walk.current ?: points.lastOrNull())?.let { mapView.controller.animateTo(it.toGeo()) }
                            },
                        ) { Text("⌖ 跟隨") }
                        Button(
                            onClick = { withLocationPermission(onLocate) },
                            enabled = !locating,
                        ) { Text(if (locating) "定位中…" else "◎ 我的位置") }
                        Button(
                            onClick = { showAltitudeDialog = true },
                        ) { Text("⛰ 海拔") }
                    }
                    jumpTarget?.let { target ->
                        Surface(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(12.dp),
                            tonalElevation = 6.dp,
                            shadowElevation = 4.dp,
                            shape = MaterialTheme.shapes.medium,
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text("📍 ${target.coordsText()}")
                                AddressText.line(targetAddress)?.let {
                                    Text(
                                        it,
                                        style = MaterialTheme.typography.bodySmall,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                JumpDistanceText.fromCurrent(walk.current ?: myLocation, target)?.let {
                                    Text(it, style = MaterialTheme.typography.bodySmall)
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(
                                        onClick = {
                                            withLocationPermission {
                                                vm.jump(context, label = AddressText.label(targetAddress))
                                                follow = true
                                            }
                                        },
                                    ) { Text("跳到這裡") }
                                    OutlinedButton(onClick = { addFavoriteName = AddressText.label(targetAddress).orEmpty(); addFavoriteFor = target }) { Text("☆ 收藏") }
                                    TextButton(onClick = vm::clearJumpTarget) { Text("取消") }
                                }
                            }
                        }
                    }
                }
                ControlPanel(
                    walk = walk,
                    planned = planned,
                    planning = planning,
                    canStart = canStart,
                    speed = speed,
                    progress = progress,
                    stepsWarning = stepsWarning,
                    dailyRoute = dailyRoute,
                    onSpeedChange = { vm.repository.baseSpeed.value = it },
                    onGoalChange = { AppGraph.dailySteps.setGoal(it) },
                    onClear = vm::clear,
                    onStart = {
                        withLocationPermission {
                            val client = HealthConnectSupport.clientOrNull(context)
                            if (client == null) {
                                vm.repository.stepsWarning.value = null
                                vm.start(context)
                                val msg = if (
                                    HealthConnectClient.getSdkStatus(context) ==
                                        HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED
                                ) {
                                    "Health Connect 需要更新，步數不會寫入"
                                } else {
                                    "找不到 Health Connect，步數不會寫入"
                                }
                                scope.launch { snackbarState.showSnackbar(msg) }
                            } else {
                                scope.launch {
                                    val granted = try {
                                        client.permissionController.getGrantedPermissions()
                                    } catch (e: CancellationException) {
                                        throw e
                                    } catch (_: Exception) {
                                        emptySet()
                                    }
                                    if (!granted.containsAll(HealthConnectSupport.PERMISSIONS)) {
                                        showStepConsent = true
                                    } else {
                                        vm.repository.stepsWarning.value = null
                                        vm.start(context)
                                    }
                                }
                            }
                        }
                    },
                    onPause = { vm.pause(context) },
                    onResume = { vm.resume(context) },
                    onStop = { vm.stop(context) },
                    onReplan = vm::replan,
                    onSaveDailyRoute = vm::saveDailyRoute,
                    onSaveFavorite = { p -> addFavoriteFor = p },
                    savedRoutes = savedRoutes,
                    onSaveRoute = vm::saveRoute,
                    onLoadRoute = vm::loadSavedRoute,
                    onDeleteRoute = { saved -> vm.removeSavedRoute(saved.id) },
                    onImportGpx = vm::importGpx,
                    onImportFailed = vm::onImportFailed,
                    onRandomLoop = { vm.randomLoop(it) },
                )
            }
        }
    }

    if (showJumpDialog) {
        JumpDialog(
            current = walk.current ?: myLocation,
            search = vm::searchPlaces,
            onJump = {
                showJumpDialog = false
                jumpTo(it, null)
            },
            onPick = {
                showJumpDialog = false
                jumpTo(it.point, it.name)
            },
            onDismiss = { showJumpDialog = false },
        )
    }

    if (showFavoritesDialog) {
        FavoritesDialog(
            favorites = favorites,
            current = walk.current ?: myLocation,
            onJump = { fav ->
                showFavoritesDialog = false
                jumpTo(fav.point, null)
            },
            onDelete = { fav -> vm.removeFavorite(fav.id) },
            onDismiss = { showFavoritesDialog = false },
        )
    }

    if (showHistoryDialog) {
        JumpHistoryDialog(
            entries = jumpHistory,
            favorites = favorites,
            current = walk.current ?: myLocation,
            onJump = { entry ->
                showHistoryDialog = false
                jumpTo(entry.point, null)
            },
            onFavorite = { entry ->
                showHistoryDialog = false
                addFavoriteFor = entry.point
            },
            onClear = vm::clearJumpHistory,
            onDismiss = { showHistoryDialog = false },
        )
    }

    addFavoriteFor?.let { point ->
        AddFavoriteDialog(
            point = point,
            initialName = addFavoriteName,
            onSave = { name ->
                addFavoriteFor = null
                addFavoriteName = ""
                vm.addFavorite(name, point)
            },
            onDismiss = {
                addFavoriteFor = null
                addFavoriteName = ""
            },
        )
    }

    if (showAltitudeDialog) {
        AltitudeDialog(
            current = baseAltitude,
            onSave = { meters ->
                showAltitudeDialog = false
                AppGraph.altitude.set(meters)
            },
            onReset = {
                showAltitudeDialog = false
                AppGraph.altitude.reset()
            },
            onDismiss = { showAltitudeDialog = false },
        )
    }
}

private fun rebuildOverlays(
    map: MapView,
    vm: MainViewModel,
    points: List<LatLng>,
    route: List<LatLng>?,
    jumpTarget: LatLng?,
    editable: Boolean,
    currentMarker: Marker,
    current: LatLng?,
) {
    map.overlays.clear()
    map.overlays.add(
        MapEventsOverlay(object : MapEventsReceiver {
            override fun singleTapConfirmedHelper(p: GeoPoint?): Boolean {
                if (p != null) vm.selectJumpTarget(LatLng(p.latitude, p.longitude))
                return true
            }
            override fun longPressHelper(p: GeoPoint?): Boolean {
                if (p != null && editable) vm.addPoint(LatLng(p.latitude, p.longitude))
                return true
            }
        }),
    )
    if (route != null) {
        map.overlays.add(
            Polyline(map).apply {
                setPoints(route.map { it.toGeo() })
                outlinePaint.color = 0xFF1E88E5.toInt()
                outlinePaint.strokeWidth = 10f
            },
        )
    }
    points.forEachIndexed { i, p ->
        val role = waypointRole(i, points.size)
        map.overlays.add(
            Marker(map).apply {
                position = p.toGeo()
                icon = MarkerIcons.forRole(map.context, role)
                when (role) {
                    WaypointRole.Start, WaypointRole.End -> {
                        setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                        setDragOffset(MarkerIcons.pinDragOffsetMm(map.context))
                    }
                    is WaypointRole.Middle ->
                        setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                }
                isDraggable = editable
                setOnMarkerClickListener { _, _ ->
                    if (editable) vm.removePoint(i)
                    true
                }
                setOnMarkerDragListener(object : Marker.OnMarkerDragListener {
                    override fun onMarkerDrag(marker: Marker?) {}
                    override fun onMarkerDragStart(marker: Marker?) {}
                    override fun onMarkerDragEnd(marker: Marker?) {
                        marker?.position?.let { vm.movePoint(i, LatLng(it.latitude, it.longitude)) }
                    }
                })
            },
        )
    }
    if (jumpTarget != null) {
        map.overlays.add(
            Marker(map).apply {
                position = jumpTarget.toGeo()
                icon = map.context.getDrawable(android.R.drawable.star_big_on)
                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                isDraggable = false
                setInfoWindow(null)
                setOnMarkerClickListener { _, _ -> true }
            },
        )
    }
    if (current != null) {
        currentMarker.position = current.toGeo()
        map.overlays.add(currentMarker)
    }
    map.invalidate()
}
