package com.walkapp.ui

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.walkapp.AppGraph
import com.walkapp.geo.LatLng
import com.walkapp.route.GpxParser
import com.walkapp.walk.WalkState
import com.walkapp.walk.WalkStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** MainViewModel 的匯入 GPX 與「我的路線」流程（Robolectric 提供 SharedPreferences）。 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class MainViewModelRouteLibraryTest {

    private val dispatcher = UnconfinedTestDispatcher()

    private val start = LatLng(25.0, 121.5)
    private val corner = LatLng(25.001, 121.5)
    private val end = LatLng(25.001, 121.501)
    private val gpx = """<gpx><trk><trkseg>
        <trkpt lat="25.0" lon="121.5"/><trkpt lat="25.001" lon="121.5"/><trkpt lat="25.001" lon="121.501"/>
        </trkseg></trk></gpx>"""

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        AppGraph.init(ApplicationProvider.getApplicationContext())
        // AppGraph 是全域物件，每個測試先清空「我的路線」並回到閒置。
        AppGraph.savedRoutes.routes.value.forEach { AppGraph.savedRoutes.remove(it.id) }
        AppGraph.walkRepository.state.value = WalkState()
    }

    @After
    fun tearDown() {
        AppGraph.walkRepository.state.value = WalkState()
        Dispatchers.resetMain()
    }

    private fun newVm() = MainViewModel().also { it.parseDispatcher = dispatcher }

    @Test
    fun importGpx_usesTrackAsRoute_withoutPlanning() = runTest(dispatcher) {
        val vm = newVm()
        val messages = mutableListOf<String>()
        backgroundScope.launch { vm.snackbar.toList(messages) }

        vm.importGpx(gpx)

        val planned = vm.plannedRoute.value!!
        assertEquals(listOf(start, end), vm.points.value)
        assertEquals(listOf(start, corner, end), planned.route.points)
        assertFalse(planned.isFallback)
        assertFalse(vm.planning.value)
        assertTrue(vm.canStart.value)
        assertEquals(listOf(RouteLibraryText.imported(planned.route.totalLength, 3)), messages)
    }

    @Test
    fun importGpx_countsRetainedPointsAfterDeduplication() = runTest(dispatcher) {
        val vm = newVm()
        val messages = mutableListOf<String>()
        backgroundScope.launch { vm.snackbar.toList(messages) }
        val point = """<trkpt lat="0" lon="0"/>"""

        vm.importGpx("""<gpx><trk><trkseg>$point$point<trkpt lat="0" lon="0.001"/></trkseg></trk></gpx>""")

        assertEquals(2, vm.plannedRoute.value!!.route.points.size)
        assertTrue(messages.single().endsWith("保留 2 個點"))
    }

    @Test
    fun importGpx_invalidFile_showsError_andKeepsCurrentRoute() = runTest(dispatcher) {
        val vm = newVm()
        val messages = mutableListOf<String>()
        backgroundScope.launch { vm.snackbar.toList(messages) }
        vm.importGpx(gpx)
        messages.clear()

        vm.importGpx("<kml/>")

        assertEquals(listOf(start, end), vm.points.value)
        assertEquals(3, vm.plannedRoute.value!!.route.points.size)
        assertEquals(listOf(RouteLibraryText.importError(GpxParser.Reason.NOT_GPX)), messages)
    }

    @Test
    fun importGpx_duplicatePoints_explainsUsableCount_andKeepsCurrentRoute() = runTest(dispatcher) {
        val vm = newVm()
        val messages = mutableListOf<String>()
        backgroundScope.launch { vm.snackbar.toList(messages) }
        vm.importGpx(gpx)
        messages.clear()

        val point = """<trkpt lat="0" lon="0"/>"""
        vm.importGpx("<gpx><trk><trkseg>$point$point$point</trkseg></trk></gpx>")

        assertEquals(listOf("匯入 GPX 失敗：可用的點少於 2 個，獨立地標不計入。請匯出軌跡或路線，並檢查重複或無效的座標"), messages)
        assertEquals(listOf(start, end), vm.points.value)
        assertEquals(listOf(start, corner, end), vm.plannedRoute.value!!.route.points)
    }

    @Test
    fun importGpx_waypointsOnly_suggestsTrackOrRoute_andKeepsCurrentRoute() = runTest(dispatcher) {
        val vm = newVm()
        val messages = mutableListOf<String>()
        backgroundScope.launch { vm.snackbar.toList(messages) }
        vm.importGpx(gpx)
        val previous = vm.plannedRoute.value!!
        messages.clear()

        vm.importGpx("""<gpx><wpt lat="0" lon="0"/><wpt lat="0" lon="0.01"/></gpx>""")

        assertTrue(messages.single().contains("獨立地標不計入"))
        assertTrue(messages.single().contains("請匯出軌跡或路線"))
        assertEquals(previous, vm.plannedRoute.value)
        assertEquals(listOf(start, end), vm.points.value)
    }

    @Test
    fun importGpx_ignoredWhileWalking() = runTest(dispatcher) {
        val vm = newVm()
        val messages = mutableListOf<String>()
        backgroundScope.launch { vm.snackbar.toList(messages) }
        AppGraph.walkRepository.state.value = WalkState(status = WalkStatus.WALKING)

        vm.importGpx(gpx)

        assertTrue(vm.points.value.isEmpty())
        assertEquals(null, vm.plannedRoute.value)
        assertTrue(messages.isEmpty())
    }

    @Test
    fun saveRoute_thenClear_thenLoad_restoresRoute() = runTest(dispatcher) {
        val vm = newVm()
        val messages = mutableListOf<String>()
        backgroundScope.launch { vm.snackbar.toList(messages) }
        vm.importGpx(gpx)

        vm.saveRoute("河堤")

        val saved = AppGraph.savedRoutes.routes.value.single()
        assertEquals("河堤", saved.name)
        assertEquals(listOf(start, end), saved.waypoints)
        assertEquals(listOf(start, corner, end), saved.route.points)
        assertEquals(RouteLibraryText.saved("河堤"), messages.last())

        vm.clear()
        assertTrue(vm.points.value.isEmpty())
        assertEquals(null, vm.plannedRoute.value)

        vm.loadSavedRoute(saved)

        assertEquals(listOf(start, end), vm.points.value)
        assertEquals(listOf(start, corner, end), vm.plannedRoute.value!!.route.points)
        assertTrue(vm.canStart.value)
        assertEquals(RouteLibraryText.loaded("河堤", saved.route.totalLength), messages.last())
    }

    @Test
    fun saveRoute_withoutRoute_doesNothing() = runTest(dispatcher) {
        val vm = newVm()

        vm.saveRoute("河堤")

        assertTrue(AppGraph.savedRoutes.routes.value.isEmpty())
    }

    @Test
    fun removeSavedRoute_deletesIt() = runTest(dispatcher) {
        val vm = newVm()
        vm.importGpx(gpx)
        vm.saveRoute("河堤")
        val id = AppGraph.savedRoutes.routes.value.single().id

        vm.removeSavedRoute(id)

        assertTrue(vm.savedRoutes.value.isEmpty())
    }
}
