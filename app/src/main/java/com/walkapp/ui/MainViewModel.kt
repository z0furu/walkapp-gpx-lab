package com.walkapp.ui

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.walkapp.AppGraph
import com.walkapp.auto.DailyRoute
import com.walkapp.geo.AddResult
import com.walkapp.geo.AddressLookup
import com.walkapp.geo.AddressState
import com.walkapp.geo.Favorite
import com.walkapp.geo.JumpHistoryEntry
import com.walkapp.geo.LatLng
import com.walkapp.geo.NominatimClient
import com.walkapp.geo.Place
import com.walkapp.geo.SharedLocation
import com.walkapp.geo.resolveLocation
import com.walkapp.route.GpxParser
import com.walkapp.route.OsrmClient
import com.walkapp.route.RandomLoop
import com.walkapp.route.PlannedRoute
import com.walkapp.route.Route
import com.walkapp.route.RoutePlanner
import com.walkapp.route.SaveRouteResult
import com.walkapp.route.SavedRoute
import com.walkapp.walk.WalkRepository
import com.walkapp.walk.WalkService
import com.walkapp.walk.isEditable
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.random.Random

class MainViewModel : ViewModel() {
    val repository: WalkRepository = AppGraph.walkRepository
    val dailyRoute: StateFlow<DailyRoute?> = AppGraph.dailyRoute.saved
    val favorites: StateFlow<List<Favorite>> = AppGraph.favorites.favorites
    val savedRoutes: StateFlow<List<SavedRoute>> = AppGraph.savedRoutes.routes
    val jumpHistory: StateFlow<List<JumpHistoryEntry>> = AppGraph.jumpHistory.entries
    private val planner = RoutePlanner(OsrmClient())
    private val nominatim = NominatimClient()
    private val addressLookup = AddressLookup(viewModelScope, nominatim::reverse)
    val jumpTargetAddress: StateFlow<AddressState> = addressLookup.state
    private val editor = WaypointEditor()

    private val _points = MutableStateFlow<List<LatLng>>(emptyList())
    val points: StateFlow<List<LatLng>> = _points.asStateFlow()

    private val _snackbar = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val snackbar: SharedFlow<String> = _snackbar.asSharedFlow()

    private val _myLocation = MutableStateFlow<LatLng?>(null)
    /** 最近一次定位取得的最終位置。 */
    val myLocation: StateFlow<LatLng?> = _myLocation.asStateFlow()

    private val _recenter = MutableSharedFlow<LatLng>(extraBufferCapacity = 4)
    /** 地圖需要置中到的位置（暫時位置與最終位置都會送）。 */
    val recenter: SharedFlow<LatLng> = _recenter.asSharedFlow()

    private val _locating = MutableStateFlow(false)
    /** 定位進行中。 */
    val locating: StateFlow<Boolean> = _locating.asStateFlow()

    /** 這次定位開始後使用者是否拖動過地圖；為 true 時這次定位不再送置中。 */
    private var draggedSinceLocate = false

    /** MapScreen 在使用者拖動地圖時呼叫。 */
    fun onUserDraggedMap() {
        draggedSinceLocate = true
    }

    private fun requestRecenter(p: LatLng) {
        if (!draggedSinceLocate) _recenter.tryEmit(p)
    }

    private var locateJob: Job? = null

    /**
     * 兩段定位。進行中再呼叫會被忽略。
     * [addAsFirstPoint] 為 true 且路線點為空時，把最終位置加成第 1 點。
     */
    fun locate(
        last: suspend () -> LatLng?,
        current: suspend () -> LatLng?,
        addAsFirstPoint: Boolean,
    ) {
        if (locateJob?.isActive == true) return
        draggedSinceLocate = false
        _locating.value = true
        locateJob = viewModelScope.launch {
            try {
                val final = resolveLocation(last, current, onInterim = ::requestRecenter)
                if (final == null) {
                    _snackbar.tryEmit("無法取得目前位置，請確認定位已開啟")
                    return@launch
                }
                _myLocation.value = final
                requestRecenter(final)
                if (addAsFirstPoint && _points.value.isEmpty()) addPoint(final)
            } finally {
                _locating.value = false
            }
        }
    }

    private val coordinator = RoutePlanningCoordinator(
        scope = viewModelScope,
        plan = planner::plan,
        onFallback = { _snackbar.tryEmit("路線規劃失敗，改用直線") },
    )
    val plannedRoute: StateFlow<PlannedRoute?> = coordinator.plannedRoute
    val planning: StateFlow<Boolean> = coordinator.planning

    private val _jumpTarget = MutableStateFlow<LatLng?>(null)
    val jumpTarget: StateFlow<LatLng?> = _jumpTarget.asStateFlow()

    private val _shortcutJump = MutableStateFlow<ShortcutJump?>(null)
    val shortcutJump: StateFlow<ShortcutJump?> = _shortcutJump.asStateFlow()

    fun onShortcutJump(j: ShortcutJump) {
        _shortcutJump.value = j
    }

    fun consumeShortcutJump() {
        _shortcutJump.value = null
    }

    private val _sharedLocation = MutableStateFlow<SharedLocation?>(null)
    val sharedLocation: StateFlow<SharedLocation?> = _sharedLocation.asStateFlow()

    fun onSharedLocation(s: SharedLocation) {
        _sharedLocation.value = s
    }

    fun consumeSharedLocation() {
        _sharedLocation.value = null
    }

    // 冷啟動時 snackbar 尚無訂閱者會掉訊息，所以失敗也用狀態帶到地圖畫面
    private val _sharedLocationFailed = MutableStateFlow(false)
    val sharedLocationFailed: StateFlow<Boolean> = _sharedLocationFailed.asStateFlow()

    fun onSharedLocationFailed() {
        _sharedLocationFailed.value = true
    }

    fun consumeSharedLocationFailed() {
        _sharedLocationFailed.value = false
    }

    private val editable
        get() = repository.state.value.status.isEditable

    fun selectJumpTarget(p: LatLng) {
        _jumpTarget.value = p
        addressLookup.request(p)
    }

    fun clearJumpTarget() {
        _jumpTarget.value = null
        addressLookup.clear()
    }

    suspend fun searchPlaces(query: String): List<Place> = nominatim.search(query)

    fun currentPosition(): LatLng? = repository.state.value.current ?: _myLocation.value

    fun jump(context: Context, label: String? = null) {
        val p = _jumpTarget.value ?: return
        val d = JumpDistanceText.between(currentPosition(), p)
        repository.pendingJump = p
        ContextCompat.startForegroundService(
            context,
            Intent(context, WalkService::class.java).setAction(WalkService.ACTION_JUMP),
        )
        JumpDistanceText.jumped(d, label)?.let { _snackbar.tryEmit(it) }
        AppGraph.jumpHistory.record(p)
        editor.clear()
        editor.add(p)
        changed()
        _jumpTarget.value = null
        addressLookup.clear()
    }

    fun addPoint(p: LatLng) {
        if (!editable) return
        if (!editor.add(p)) {
            _snackbar.tryEmit("最多 ${WaypointEditor.MAX_POINTS} 個點")
            return
        }
        changed()
    }

    fun removePoint(i: Int) {
        if (!editable) return
        editor.removeAt(i)
        changed()
    }

    fun movePoint(i: Int, p: LatLng) {
        if (!editable) return
        editor.move(i, p)
        changed()
    }

    fun clear() {
        if (!editable) return
        editor.clear()
        changed()
    }

    /** 以目前位置（無則第一個路線點）為起終點，產生隨機環狀路線。 */
    fun randomLoop(radiusM: Int, random: Random = Random.Default) {
        if (!editable) return
        val center = currentPosition() ?: editor.points.firstOrNull()
        if (center == null) {
            _snackbar.tryEmit(RandomLoopText.NO_LOCATION)
            return
        }
        editor.clear()
        RandomLoop.waypoints(center, radiusM, random).forEach(editor::add)
        changed()
        _recenter.tryEmit(center)
        _snackbar.tryEmit(
            RandomLoopText.generated(radiusM.coerceIn(RandomLoop.MIN_RADIUS_M, RandomLoop.MAX_RADIUS_M)),
        )
    }

    fun replan() {
        if (!editable) return
        coordinator.schedule(editor.points, 0)
    }

    val canStart: StateFlow<Boolean> =
        combine(_points, plannedRoute, planning) { pts, route, busy ->
            pts.size >= 2 && route != null && !busy
        }.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    fun start(context: Context) {
        if (!editable || !canStart.value) return
        val planned = plannedRoute.value ?: return
        repository.pendingRoute = planned.route
        ContextCompat.startForegroundService(
            context,
            Intent(context, WalkService::class.java).setAction(WalkService.ACTION_START),
        )
    }

    fun saveDailyRoute() {
        if (!editable || !canStart.value) return
        val planned = plannedRoute.value ?: return
        val saved = AppGraph.dailyRoute.save(editor.points, planned.route.points)
        _snackbar.tryEmit(DailyRouteText.saved(saved.route.totalLength))
    }

    /** 把目前規劃好的路線存進「我的路線」。 */
    fun saveRoute(name: String) {
        if (!editable || !canStart.value) return
        val planned = plannedRoute.value ?: return
        // 防呆：路線少於 2 個點時 SavedRoutesStore.add 會丟例外，讓 App 閃退。
        if (planned.route.points.size < 2) return
        val msg = when (val result = AppGraph.savedRoutes.add(name, editor.points, planned.route.points)) {
            is SaveRouteResult.Saved -> RouteLibraryText.saved(result.route.name)
            SaveRouteResult.Full -> RouteLibraryText.full()
        }
        _snackbar.tryEmit(msg)
    }

    fun removeSavedRoute(id: Long) {
        AppGraph.savedRoutes.remove(id)
    }

    fun loadSavedRoute(saved: SavedRoute) {
        if (loadRoute(saved.waypoints, saved.route)) {
            _snackbar.tryEmit(RouteLibraryText.loaded(saved.name, saved.route.totalLength))
        }
    }

    /** 解析 GPX 用的 dispatcher；檔案最大 10 MB，不能在主執行緒解析。測試可以換掉。 */
    internal var parseDispatcher: CoroutineDispatcher = Dispatchers.Default

    /** 匯入 GPX 文字；以軌跡的起點與終點當作路線點，沿整條軌跡走。 */
    fun importGpx(text: String) {
        if (!editable) return
        viewModelScope.launch {
            val msg = when (val result = withContext(parseDispatcher) { GpxParser.parse(text) }) {
                is GpxParser.Result.Error -> RouteLibraryText.importError(result.reason)
                is GpxParser.Result.Ok -> {
                    val route = withContext(parseDispatcher) { Route(result.points) }
                    if (!loadRoute(listOf(result.points.first(), result.points.last()), route)) return@launch
                    RouteLibraryText.imported(route.totalLength, route.points.size)
                }
            }
            _snackbar.tryEmit(msg)
        }
    }

    fun onImportFailed(message: String) {
        _snackbar.tryEmit(message)
    }

    /**
     * 不經過 OSRM，直接採用給定的路線。之後若再改路線點，會照一般流程重新規劃。
     * 路線點超過上限時只保留前 [WaypointEditor.MAX_POINTS] - 1 個與終點。
     */
    private fun loadRoute(waypoints: List<LatLng>, route: Route): Boolean {
        if (!editable || route.points.size < 2) return false
        val pts = if (waypoints.size >= 2) waypoints else listOf(route.points.first(), route.points.last())
        val kept = if (pts.size > WaypointEditor.MAX_POINTS) {
            pts.take(WaypointEditor.MAX_POINTS - 1) + pts.last()
        } else {
            pts
        }
        editor.clear()
        kept.forEach(editor::add)
        _points.value = editor.points
        coordinator.setFixed(PlannedRoute(route, isFallback = false))
        _recenter.tryEmit(route.points.first())
        return true
    }

    fun addFavorite(name: String, point: LatLng) {
        val msg = when (val result = AppGraph.favorites.add(name, point)) {
            is AddResult.Added -> FavoriteText.added(result.favorite.name)
            AddResult.Full -> FavoriteText.full()
            AddResult.Duplicate -> FavoriteText.duplicate()
        }
        _snackbar.tryEmit(msg)
    }

    fun removeFavorite(id: Long) {
        AppGraph.favorites.remove(id)
    }

    fun clearJumpHistory() {
        AppGraph.jumpHistory.clear()
    }

    fun pause(context: Context) = send(context, WalkService.ACTION_PAUSE)
    fun resume(context: Context) = send(context, WalkService.ACTION_RESUME)
    fun stop(context: Context) = send(context, WalkService.ACTION_STOP)

    private fun send(context: Context, action: String) {
        context.startService(Intent(context, WalkService::class.java).setAction(action))
    }

    private fun changed() {
        _points.value = editor.points
        coordinator.schedule(editor.points, 500)
    }
}
