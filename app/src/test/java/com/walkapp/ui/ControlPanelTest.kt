package com.walkapp.ui

import android.Manifest
import android.hardware.Sensor
import android.hardware.SensorManager
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performScrollTo
import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.ViewModelProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.walkapp.AppGraph
import com.walkapp.geo.LatLng
import com.walkapp.route.PlannedRoute
import com.walkapp.route.Route
import com.walkapp.route.SaveRouteResult
import com.walkapp.route.SavedRoute
import com.walkapp.steps.DailyProgress
import com.walkapp.walk.PaceMode
import com.walkapp.walk.WalkState
import com.walkapp.walk.WalkStatus
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowSensor
import org.robolectric.shadows.ShadowSensorManager
import java.util.Locale

/**
 * 控制面板的畫面測試（Robolectric，在 JVM 上跑）。
 *
 * 用 NATIVE 繪圖模式：用真的斷行程式量文字，LEGACY 的 ShadowLineBreaker 量出的行寬、行高都是 0。
 *
 * 不要用 @Config(qualifiers = "w4xxdp-…") 之類把螢幕設得比對話框偏好寬度（320dp）寬：
 * 對話框是 WRAP_CONTENT 視窗，Android 的 ViewRootImpl.measureHierarchy 會先用 320dp 量，
 * 內容（文字欄位最小 280dp + 左右邊距 48dp = 328dp）放不下才改用整個螢幕寬再量一次。
 * 文字欄位因此每次排版都先量成 272dp 再改成 280dp，Compose 把這種「不影響外層」的重新量測
 * 延到下一次繪製時處理；但 Robolectric 的視窗沒有有效的 Surface，從不繪製，
 * 待處理的量測永遠清不掉，Compose 一直不閒置（AppNotIdleException，LEGACY 模式下則是一直排版到記憶體不足）。
 * 預設螢幕（320dp 寬）只量一次，沒有這個問題。實機會正常繪製，App 本身不受影響。
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ControlPanelTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val a = LatLng(25.0330, 121.5654)
    private val b = LatLng(25.0340, 121.5654)
    private val c = LatLng(25.0350, 121.5660)
    private val route = Route(listOf(a, b, c))

    /** 按鈕觸發的動作，依順序記下來。 */
    private val events = mutableListOf<String>()

    @Before
    fun reset() {
        // AppGraph.walkRepository 是全域物件，每個測試先還原。
        AppGraph.walkRepository.paceMode.value = PaceMode.MANUAL
        AppGraph.walkRepository.targetSteps.value = 3000L
        AppGraph.walkRepository.targetMinutes.value = 30
    }

    private fun show(
        walk: WalkState = WalkState(),
        planned: PlannedRoute? = null,
        canStart: Boolean = false,
        speed: Double = 1.0,
        savedRoutes: List<SavedRoute> = emptyList(),
        onLoadRoute: (SavedRoute) -> Unit = { events += "load:${it.name}" },
    ) {
        val selectedSpeed = mutableStateOf(speed)
        compose.setContent {
            ControlPanel(
                walk = walk,
                planned = planned,
                planning = false,
                canStart = canStart,
                speed = selectedSpeed.value,
                progress = DailyProgress(steps = 1200, goal = 8000),
                stepsWarning = null,
                dailyRoute = null,
                onSpeedChange = { selectedSpeed.value = it },
                onGoalChange = {},
                onClear = { events += "clear" },
                onStart = { events += "start" },
                onPause = { events += "pause" },
                onResume = { events += "resume" },
                onStop = { events += "stop" },
                onReplan = { events += "replan" },
                onSaveDailyRoute = { events += "saveDaily" },
                onSaveFavorite = {},
                savedRoutes = savedRoutes,
                onSaveRoute = { events += "saveRoute:$it" },
                onLoadRoute = onLoadRoute,
                onDeleteRoute = { events += "delete:${it.name}" },
                onImportGpx = { events += "import" },
                onImportFailed = { events += "importFailed:$it" },
                onRandomLoop = { events += "randomLoop:$it" },
            )
        }
    }

    private fun km(meters: Double) = String.format(Locale.US, "%.2f", meters / 1000)

    @Test
    fun sensorComparison_rejectsResetsEvenAboveBaseline() {
        val start = StepSample(100, 0)
        val delta = StepSample(110, 50).since(start, null)
        assertEquals(StepSample(10, 50), delta)
        assertEquals(null, StepSample(111, 0).since(start, delta))
        assertEquals(null, StepSample(105, 52).since(start, delta))
    }

    @Test
    fun sensorDialog_countsOnlyNewSteps_andFreezesOnStop() {
        shadowOf(compose.activity.application).grantPermissions(Manifest.permission.ACTIVITY_RECOGNITION)
        val manager = shadowOf(compose.activity.getSystemService(SensorManager::class.java))
        val sensor = ShadowSensor.newInstance(Sensor.TYPE_STEP_COUNTER)
        manager.addSensor(sensor)
        val accelerometer = ShadowSensor.newInstance(Sensor.TYPE_ACCELEROMETER)
        manager.addSensor(accelerometer)
        fun send(value: Float) {
            compose.runOnIdle {
                val event = ShadowSensorManager.createSensorEvent(1)
                event.sensor = sensor
                event.values[0] = value
                manager.sendSensorEventToListeners(event)
            }
            compose.waitForIdle()
        }
        show(walk = WalkState(steps = 85))
        compose.onNodeWithText("手機計步測試").performClick()
        compose.onNodeWithText("開始測試").performClick()
        send(1000f)
        compose.runOnIdle {
            listOf(0f, 2f, -2f, 2f).forEachIndexed { index, x ->
                val event = ShadowSensorManager.createSensorEvent(3)
                event.sensor = accelerometer
                event.timestamp = index * 250_000_000L
                event.values[0] = x
                manager.sendSensorEventToListeners(event)
            }
        }
        compose.onNodeWithText("搖動估計  1 次　頻率  2.00 Hz").assertExists()
        send(1012f)
        compose.onNodeWithText("手機感測  12 步").assertExists()
        compose.onNodeWithText("模擬估算  0 步").assertExists()
        compose.onNodeWithText("停止測試").performClick()
        send(1030f)
        compose.onNodeWithText("搖動估計  1 次　頻率  2.00 Hz").assertExists()
        compose.onNodeWithText("手機感測  12 步").assertExists()
        compose.onNodeWithText("開始測試").performClick()
        send(1040f)
        compose.onNodeWithText("搖動估計  1 次　頻率  2.00 Hz").assertDoesNotExist()
        compose.onNodeWithText("手機感測  0 步").assertExists()
    }

    @Test
    fun sensorDialog_opensWithoutStartingWalk() {
        show()
        compose.onNodeWithText("手機計步測試").performClick()
        compose.onNodeWithText("手機感測  —").assertExists()
        compose.onNodeWithText("模擬估算  —").assertExists()
        compose.onNodeWithText("關閉").performClick()
        assertEquals(emptyList<String>(), events)
    }

    @Test
    fun idle_withoutRoute_showsHint_andLibraryButtons() {
        show()

        compose.onNodeWithText("長按地圖加入路線點（至少 2 點）").assertExists()
        compose.onNodeWithText("今日模擬步數（已同步） 1200 / 8000").assertExists()
        compose.onNodeWithText("每日路線：未設定").assertExists()
        compose.onNodeWithText("▶ 開始").assertIsNotEnabled()
        compose.onNodeWithText(RouteLibraryText.IMPORT_BUTTON).assertExists()
        compose.onNodeWithText(RouteLibraryText.LIBRARY_BUTTON).assertExists()
        // 還沒有路線，不能存。
        compose.onNodeWithText(RouteLibraryText.SAVE_BUTTON).assertDoesNotExist()
        compose.onNodeWithText("設為每日路線").assertDoesNotExist()
    }

    @Test
    fun plannedRoute_showsDistanceAndTime_andStarts() {
        show(planned = PlannedRoute(route, isFallback = false), canStart = true, speed = 1.0)

        val initial = requireNotNull(routeEstimateText(route.totalLength, 1.0, false))
        compose.onNodeWithText(initial).assertExists()
        compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.SetProgress))
            .performSemanticsAction(SemanticsActions.SetProgress) { it(1.5f) }
        compose.onNodeWithText(initial).assertDoesNotExist()
        compose.onNodeWithText(requireNotNull(routeEstimateText(route.totalLength, 1.5, false))).assertExists()
        compose.onNodeWithText(RouteLibraryText.SAVE_BUTTON).assertExists()
        compose.onNodeWithText("重新規劃").assertDoesNotExist()

        compose.onNodeWithText("▶ 開始").assertIsEnabled().performScrollTo().performClick()

        assertEquals(listOf("start"), events)
    }

    @Test
    fun fallbackRoute_offersReplan() {
        show(planned = PlannedRoute(route, isFallback = true), canStart = true)

        compose.onNodeWithText("重新規劃").performClick()

        assertEquals(listOf("replan"), events)
    }

    @Test
    fun saveRoute_opensDialog_andSavesName() {
        show(planned = PlannedRoute(route, isFallback = false), canStart = true)

        compose.onNodeWithText(RouteLibraryText.SAVE_BUTTON).performClick()
        compose.onNodeWithText("名稱（可留空）").assertExists()
        compose.onNode(hasSetTextAction()).performTextInput("河堤")
        compose.onNodeWithText("儲存").performClick()

        assertEquals(listOf("saveRoute:河堤"), events)
        compose.onNodeWithText("名稱（可留空）").assertDoesNotExist()
    }

    @Test
    fun library_reverseLoadsFullTrack_withoutChangingOriginal() {
        AppGraph.init(compose.activity)
        val previous = AppGraph.walkRepository.state.value
        val store = AppGraph.savedRoutes
        val saved = (store.add("河堤步道往公園", listOf(a, c), route.points) as SaveRouteResult.Saved).route
        try {
            AppGraph.walkRepository.state.value = WalkState()
            val vm = ViewModelProvider(compose.activity)[MainViewModel::class.java]
            val original = vm.savedRoutes.value.toList()
            show(savedRoutes = original) {
                events += it.name
                vm.loadSavedRoute(it)
            }

            compose.onNodeWithText(RouteLibraryText.LIBRARY_BUTTON).performClick()
            compose.onNodeWithText("反向載入").performClick()
            compose.onNodeWithText(saved.name).assertDoesNotExist()

            assertEquals(listOf("河堤步道往公園（反向）"), events)
            assertEquals(WalkStatus.IDLE, AppGraph.walkRepository.state.value.status)
            assertEquals(original, vm.savedRoutes.value)
            assertEquals(listOf(c, a), vm.points.value)
            assertEquals(listOf(c, b, a), vm.plannedRoute.value!!.route.points)
            assertEquals(route.totalLength, vm.plannedRoute.value!!.route.totalLength, 0.001)
            assertEquals(false, vm.planning.value)

            compose.onNodeWithText(RouteLibraryText.LIBRARY_BUTTON).performClick()
            compose.onNodeWithText(saved.name).performClick()
            assertEquals(listOf("河堤步道往公園（反向）", saved.name), events)
            assertEquals(listOf(a, c), vm.points.value)
            assertEquals(listOf(a, b, c), vm.plannedRoute.value!!.route.points)
        } finally {
            store.remove(saved.id)
            AppGraph.walkRepository.state.value = previous
        }
    }

    @Test
    fun library_listsSavedRoutes_andLoadsTappedOne() {
        val saved = SavedRoute(1, "河堤", listOf(a, c), route, savedAtMillis = 0L)
        show(savedRoutes = listOf(saved))

        compose.onNodeWithText(RouteLibraryText.LIBRARY_BUTTON).performClick()
        compose.onNodeWithText("河堤").performClick()

        assertEquals(listOf("load:河堤"), events)
        // 載入後對話框關掉。
        compose.onNodeWithText("河堤").assertDoesNotExist()
    }

    @Test
    fun importGpx_opensDocumentPicker_forGpxTypes() {
        show()

        compose.onNodeWithText(RouteLibraryText.IMPORT_BUTTON).performClick()
        compose.waitForIdle()

        val started = shadowOf(compose.activity).nextStartedActivityForResult
        assertEquals(Intent.ACTION_OPEN_DOCUMENT, started.intent.action)
        assertEquals(
            RouteLibraryText.IMPORT_MIME_TYPES.toList(),
            started.intent.getStringArrayExtra(Intent.EXTRA_MIME_TYPES)?.toList(),
        )
    }

    @Test
    fun walking_showsPauseAndStop_hidesSetupButtons() {
        show(walk = WalkState(status = WalkStatus.WALKING, total = 1000.0, remaining = 400.0))

        compose.onNodeWithText("距離 1.00 km · 剩 0.40 km").assertExists()
        compose.onNodeWithText(RouteLibraryText.IMPORT_BUTTON).assertDoesNotExist()
        compose.onNodeWithText(RouteLibraryText.LIBRARY_BUTTON).assertDoesNotExist()
        compose.onNodeWithText("▶ 開始").assertDoesNotExist()

        compose.onNodeWithText("⏸ 暫停").performClick()
        compose.onNodeWithText("■ 停止").performClick()

        assertEquals(listOf("pause", "stop"), events)
    }

    @Test
    fun paused_offersResume() {
        show(walk = WalkState(status = WalkStatus.PAUSED, total = 1000.0, remaining = 400.0))

        compose.onNodeWithText("▶ 繼續").performClick()

        assertEquals(listOf("resume"), events)
    }

    @Test
    fun holding_offersStop_andStillAllowsImport() {
        show(walk = WalkState(status = WalkStatus.HOLDING, anchor = a))

        compose.onNodeWithText("☆ 收藏").assertExists()
        compose.onNodeWithText(RouteLibraryText.IMPORT_BUTTON).assertExists()

        compose.onNodeWithText("■ 停止").performClick()

        assertEquals(listOf("stop"), events)
    }

    @Test
    fun targetMode_showsStepAndMinuteFields() {
        AppGraph.walkRepository.paceMode.value = PaceMode.TARGET
        show(planned = PlannedRoute(route, isFallback = false), canStart = true)

        compose.onNodeWithText("這趟目標步數").assertExists()
        compose.onNodeWithText("在幾分內完成").assertExists()
        compose.onNodeWithText("距離 ${km(route.totalLength)} km").assertExists()
    }

    @Test
    fun randomLoop_pickRadius_andGenerate() {
        show()

        compose.onNodeWithText(RandomLoopText.BUTTON).performClick()
        compose.onNodeWithText(RandomLoopText.TITLE).assertExists()
        compose.onNodeWithText(RandomLoopText.radiusLabel(1000)).performClick()
        compose.onNodeWithText(RandomLoopText.CONFIRM).performClick()

        assertEquals(listOf("randomLoop:1000"), events)
        compose.onNodeWithText(RandomLoopText.TITLE).assertDoesNotExist()
    }

    @Test
    fun randomLoop_defaultRadius() {
        show()

        compose.onNodeWithText(RandomLoopText.BUTTON).performClick()
        compose.onNodeWithText(RandomLoopText.CONFIRM).performClick()

        assertEquals(listOf("randomLoop:500"), events)
    }

    @Test
    fun randomLoop_cancel() {
        show()

        compose.onNodeWithText(RandomLoopText.BUTTON).performClick()
        compose.onNodeWithText(RandomLoopText.CANCEL).performClick()

        assertEquals(emptyList<String>(), events)
        compose.onNodeWithText(RandomLoopText.TITLE).assertDoesNotExist()
    }

    @Test
    fun walking_hidesRandomLoop() {
        show(walk = WalkState(status = WalkStatus.WALKING))

        compose.onNodeWithText(RandomLoopText.BUTTON).assertDoesNotExist()
    }

    @Test
    fun stepDisclosureRequiresExplicitContinue() {
        val actions = mutableListOf<String>()
        compose.setContent {
            StepConsentDialog({ actions += "cancel" }, { actions += "request" })
        }
        compose.onNodeWithText("要將模擬步數寫入 Health Connect 嗎？").assertExists()
        compose.onNodeWithText("取消行程").performClick()
        assertEquals(listOf("cancel"), actions)
        compose.onNodeWithText("前往系統授權").performClick()
        assertEquals(listOf("cancel", "request"), actions)
    }
}
