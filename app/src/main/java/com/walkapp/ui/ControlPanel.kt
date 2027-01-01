package com.walkapp.ui

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.walkapp.AppGraph
import com.walkapp.auto.DailyRoute
import com.walkapp.geo.LatLng
import com.walkapp.geo.coordsText
import com.walkapp.route.GpxParser
import com.walkapp.route.GpxWriter
import com.walkapp.route.PlannedRoute
import com.walkapp.route.Route
import com.walkapp.route.SavedRoute
import com.walkapp.steps.DailyProgress
import com.walkapp.walk.PaceMode
import com.walkapp.walk.TargetPace
import com.walkapp.walk.WalkState
import com.walkapp.walk.WalkStatus
import com.walkapp.walk.isEditable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.ZoneId
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ControlPanel(
    walk: WalkState,
    planned: PlannedRoute?,
    planning: Boolean,
    canStart: Boolean,
    speed: Double,
    progress: DailyProgress,
    stepsWarning: String?,
    dailyRoute: DailyRoute?,
    onSpeedChange: (Double) -> Unit,
    onGoalChange: (Long) -> Unit,
    onClear: () -> Unit,
    onStart: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onStop: () -> Unit,
    onReplan: () -> Unit,
    onSaveDailyRoute: () -> Unit,
    onSaveFavorite: (LatLng) -> Unit,
    savedRoutes: List<SavedRoute>,
    onSaveRoute: (String) -> Unit,
    onLoadRoute: (SavedRoute) -> Unit,
    onDeleteRoute: (SavedRoute) -> Unit,
    onImportGpx: (String) -> Unit,
    onImportFailed: (String) -> Unit,
    onRandomLoop: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    var showGoalDialog by remember { mutableStateOf(false) }
    var showSaveRoute by remember { mutableStateOf(false) }
    var showRoutes by remember { mutableStateOf(false) }
    var showRandomLoop by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            val appContext = context.applicationContext
            scope.launch {
                // 成功時是 GPX 文字，檔案太大時是 null；讀取失敗時是 failure。
                val read: Result<String?> = withContext(Dispatchers.IO) {
                    runCatching {
                        val input = appContext.contentResolver.openInputStream(uri)
                            ?: error("cannot open")
                        input.use { GpxParser.readLimited(it, MAX_IMPORT_BYTES) }
                    }
                }
                read.fold(
                    onSuccess = { text ->
                        if (text == null) onImportFailed(RouteLibraryText.TOO_LARGE) else onImportGpx(text)
                    },
                    onFailure = { onImportFailed(RouteLibraryText.IMPORT_FAILED) },
                )
            }
        }
    }
    var pendingExport by remember { mutableStateOf<Route?>(null) }
    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(GpxExportText.MIME),
    ) { uri ->
        val route = pendingExport ?: planned?.route
        pendingExport = null
        if (uri != null) {
            val appContext = context.applicationContext
            if (route == null) {
                Toast.makeText(appContext, GpxExportText.FAILED, Toast.LENGTH_SHORT).show()
            } else {
                scope.launch {
                    val ok = withContext(Dispatchers.IO) {
                        try {
                            val gpx = GpxWriter.write(
                                route.points,
                                GpxExportText.trackName(route.totalLength),
                                System.currentTimeMillis(),
                            )
                            appContext.contentResolver.openOutputStream(uri, "wt")?.use { out ->
                                out.write(gpx.toByteArray(Charsets.UTF_8))
                                true
                            } ?: false
                        } catch (e: Exception) {
                            false
                        }
                    }
                    val msg = if (ok) GpxExportText.exported(route.totalLength) else GpxExportText.FAILED
                    Toast.makeText(appContext, msg, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }
    val repo = AppGraph.walkRepository
    val paceMode by repo.paceMode.collectAsState()
    val targetSteps by repo.targetSteps.collectAsState()
    val targetMinutes by repo.targetMinutes.collectAsState()
    var stepsInput by remember { mutableStateOf(targetSteps.toString()) }
    var minutesInput by remember { mutableStateOf(targetMinutes.toString()) }
    val parsedSteps = TargetPaceText.parseSteps(stepsInput)
    val parsedMinutes = TargetPaceText.parseMinutes(minutesInput)

    Surface(modifier = modifier.fillMaxWidth(), tonalElevation = 6.dp) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            val isSetup = walk.status.isEditable
            val isActiveWalk = walk.status == WalkStatus.WALKING ||
                walk.status == WalkStatus.PAUSED ||
                walk.status == WalkStatus.ARRIVED
            if (walk.status == WalkStatus.HOLDING) {
                walk.anchor?.let { anchor ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = if (walk.holdingAtOrigin) {
                                "已回到起點 · 維持模擬定位"
                            } else {
                                "已跳轉 · 維持在 ${anchor.coordsText()}"
                            },
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = { onSaveFavorite(anchor) }) {
                            Text("☆ 收藏")
                        }
                    }
                }
            }
            val total = planned?.route?.totalLength
            val plan = if (paceMode == PaceMode.TARGET && parsedSteps != null && parsedMinutes != null && total != null) {
                TargetPace.plan(parsedSteps, parsedMinutes.toDouble(), total)
            } else {
                null
            }
            val summary = when {
                isActiveWalk && walk.targetSteps != null ->
                    TargetPaceText.walking(walk.steps, walk.targetSteps, walk.speed)
                isActiveWalk ->
                    "距離 ${formatKm(walk.total)} km · 剩 ${formatKm(walk.remaining)} km"
                planning -> "規劃路線中…"
                total == null -> "長按地圖加入路線點（至少 2 點）"
                isSetup && paceMode == PaceMode.MANUAL -> {
                    val points = planned.route.points
                    routeEstimateText(total, speed, points.first() == points.last()) ?: "距離 ${formatKm(total)} km"
                }
                else -> "距離 ${formatKm(total)} km"
            }
            Text(summary)
            if (isSetup) {
                Row(
                    modifier = Modifier.selectableGroup(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PaceOption("依目標步數", PaceMode.TARGET, paceMode) { repo.paceMode.value = it }
                    PaceOption("手動速度", PaceMode.MANUAL, paceMode) { repo.paceMode.value = it }
                }
            }
            if (isSetup && paceMode == PaceMode.TARGET) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TargetNumberField(
                        value = stepsInput,
                        label = "這趟目標步數",
                        rangeHint = "範圍 100～30000",
                        isValid = parsedSteps != null,
                        modifier = Modifier.weight(1f),
                    ) {
                        stepsInput = it
                        TargetPaceText.parseSteps(it)?.let { parsed -> repo.targetSteps.value = parsed }
                    }
                    TargetNumberField(
                        value = minutesInput,
                        label = "在幾分內完成",
                        rangeHint = "範圍 1～600",
                        isValid = parsedMinutes != null,
                        modifier = Modifier.weight(1f),
                    ) {
                        minutesInput = it
                        TargetPaceText.parseMinutes(it)?.let { parsed -> repo.targetMinutes.value = parsed }
                    }
                }
                if (plan != null) {
                    Text(TargetPaceText.preview(plan))
                    TargetPaceText.warning(plan)?.let { warningText ->
                        Text(
                            text = warningText,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            } else if (isActiveWalk && walk.returningToStart) {
                Text("每日路線 · 回到起點後結束 · ${walk.speed} m/s")
            } else if ((isSetup && paceMode == PaceMode.MANUAL) ||
                (isActiveWalk && walk.targetSteps == null)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("速度 ${String.format(Locale.US, "%.1f", speed)} m/s")
                    Slider(
                        value = speed.toFloat(),
                        onValueChange = { onSpeedChange((it * 10).roundToInt() / 10.0) },
                        valueRange = 0.5f..1.5f,
                        steps = 9,
                        modifier = Modifier.padding(start = 8.dp),
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(modifier = Modifier.weight(1f), onClick = { showGoalDialog = true }) {
                    Text("今日模擬步數（已同步） ${progress.steps} / ${progress.goal}")
                }
                StepMonitorButton(walk.steps)
            }
            if (stepsWarning != null) {
                Text(
                    text = stepsWarning,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            if (isSetup) {
                Text(DailyRouteText.status(dailyRoute))
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                when (walk.status) {
                    WalkStatus.IDLE, WalkStatus.HOLDING -> {
                        // 目標步數模式下，plan 只有在步數、分鐘都有效時才會算出來
                        val startEnabled = when (paceMode) {
                            PaceMode.MANUAL -> canStart
                            PaceMode.TARGET -> canStart && plan != null
                        }
                        if (walk.status == WalkStatus.HOLDING) {
                            OutlinedButton(onClick = onStop) { Text("■ 停止") }
                        }
                        OutlinedButton(onClick = onClear) { Text("清除") }
                        Button(onClick = onStart, enabled = startEnabled) { Text("▶ 開始") }
                        OutlinedButton(onClick = { showRandomLoop = true }) {
                            Text(RandomLoopText.BUTTON)
                        }
                        OutlinedButton(onClick = {
                            importLauncher.launch(RouteLibraryText.IMPORT_MIME_TYPES)
                        }) { Text(RouteLibraryText.IMPORT_BUTTON) }
                        OutlinedButton(onClick = { showRoutes = true }) {
                            Text(RouteLibraryText.LIBRARY_BUTTON)
                        }
                        if (canStart) {
                            OutlinedButton(onClick = onSaveDailyRoute) { Text("設為每日路線") }
                            OutlinedButton(onClick = { showSaveRoute = true }) {
                                Text(RouteLibraryText.SAVE_BUTTON)
                            }
                            planned?.route?.let { route ->
                                OutlinedButton(onClick = {
                                    if (pendingExport != null) return@OutlinedButton
                                    pendingExport = route
                                    exportLauncher.launch(
                                        GpxExportText.fileName(System.currentTimeMillis(), ZoneId.systemDefault()),
                                    )
                                }) { Text(GpxExportText.BUTTON) }
                            }
                        }
                        if (planned?.isFallback == true) {
                            OutlinedButton(onClick = onReplan) { Text("重新規劃") }
                        }
                    }
                    WalkStatus.WALKING -> {
                        Button(onClick = onPause) { Text("⏸ 暫停") }
                        OutlinedButton(onClick = onStop) { Text("■ 停止") }
                    }
                    WalkStatus.PAUSED -> {
                        Button(onClick = onResume) { Text("▶ 繼續") }
                        OutlinedButton(onClick = onStop) { Text("■ 停止") }
                    }
                    WalkStatus.ARRIVED -> {
                        Text("已到達")
                        OutlinedButton(onClick = onStop) { Text("■ 停止") }
                    }
                }
            }
        }
    }

    if (showRandomLoop) {
        RandomLoopDialog(
            onConfirm = { radiusM ->
                showRandomLoop = false
                onRandomLoop(radiusM)
            },
            onDismiss = { showRandomLoop = false },
        )
    }

    if (showSaveRoute) {
        SaveRouteDialog(
            meters = planned?.route?.totalLength ?: 0.0,
            onSave = { name ->
                onSaveRoute(name)
                showSaveRoute = false
            },
            onDismiss = { showSaveRoute = false },
        )
    }

    if (showRoutes) {
        SavedRoutesDialog(
            routes = savedRoutes,
            onLoad = { saved ->
                onLoadRoute(saved)
                showRoutes = false
            },
            onDelete = onDeleteRoute,
            onDismiss = { showRoutes = false },
        )
    }

    if (showGoalDialog) {
        GoalDialog(
            currentGoal = progress.goal,
            onConfirm = { goal ->
                onGoalChange(goal)
                showGoalDialog = false
            },
            onDismiss = { showGoalDialog = false },
        )
    }
}

/** 配速模式的單選項目，整列都可以點。 */
@Composable
private fun PaceOption(
    text: String,
    mode: PaceMode,
    selected: PaceMode,
    onSelect: (PaceMode) -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.selectable(
            selected = selected == mode,
            role = Role.RadioButton,
            onClick = { onSelect(mode) },
        ),
    ) {
        RadioButton(selected = selected == mode, onClick = null)
        Text(text)
    }
}

/** 只收數字的輸入框，無效時顯示範圍提示。[onDigits] 只會收到全是數字的字串。 */
@Composable
private fun TargetNumberField(
    value: String,
    label: String,
    rangeHint: String,
    isValid: Boolean,
    modifier: Modifier = Modifier,
    onDigits: (String) -> Unit,
) {
    OutlinedTextField(
        value = value,
        onValueChange = { if (it.all(Char::isDigit)) onDigits(it) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        label = { Text(label) },
        isError = !isValid,
        supportingText = if (isValid) null else { { Text(rangeHint) } },
        modifier = modifier,
    )
}

@Composable
private fun GoalDialog(
    currentGoal: Long,
    onConfirm: (Long) -> Unit,
    onDismiss: () -> Unit,
) {
    var input by remember(currentGoal) { mutableStateOf(currentGoal.toString()) }
    val validGoal = input.toLongOrNull()?.takeIf { it in 1000L..30000L }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("設定每日步數目標") },
        text = {
            OutlinedTextField(
                value = input,
                onValueChange = { if (it.all(Char::isDigit)) input = it },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                label = { Text("每日目標步數") },
                supportingText = { Text("範圍 1000～30000") },
            )
        },
        confirmButton = {
            TextButton(
                onClick = {
                    validGoal?.let(onConfirm)
                },
                enabled = validGoal != null,
            ) { Text("確定") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )
}

private const val MAX_IMPORT_BYTES = 10 * 1024 * 1024
