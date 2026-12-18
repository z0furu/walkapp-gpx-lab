package org.routelab.manual.ui

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.routelab.manual.AppGraph
import org.routelab.manual.geo.LatLng
import org.routelab.manual.route.RandomLoop
import org.routelab.manual.walk.WalkState
import org.routelab.manual.walk.WalkStatus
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.random.Random

/** MainViewModel.randomLoop：以目前位置產生隨機環狀路線。 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class MainViewModelRandomLoopTest {

    private val dispatcher = UnconfinedTestDispatcher()
    private val a = LatLng(25.0, 121.5)
    private val h = LatLng(25.01, 121.51)

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        AppGraph.init(ApplicationProvider.getApplicationContext())
        AppGraph.walkRepository.state.value = WalkState()
    }

    @After
    fun tearDown() {
        AppGraph.walkRepository.state.value = WalkState()
        Dispatchers.resetMain()
    }

    private fun newVm() = MainViewModel().also { it.parseDispatcher = dispatcher }

    @Test
    fun noPosition_showsHint_andKeepsPoints() = runTest(dispatcher) {
        val vm = newVm()
        val messages = mutableListOf<String>()
        backgroundScope.launch { vm.snackbar.toList(messages) }

        vm.randomLoop(500)

        assertEquals(listOf(RandomLoopText.NO_LOCATION), messages)
        assertTrue(vm.points.value.isEmpty())
    }

    @Test
    fun usesFirstWaypoint_whenNoPosition() = runTest(dispatcher) {
        val vm = newVm()
        val messages = mutableListOf<String>()
        backgroundScope.launch { vm.snackbar.toList(messages) }
        vm.addPoint(a)

        vm.randomLoop(500, Random(1))

        assertEquals(RandomLoop.waypoints(a, 500, Random(1)), vm.points.value)
        assertEquals(RandomLoopText.generated(500), messages.last())
        assertTrue(vm.planning.value)
    }

    @Test
    fun holding_usesCurrentPosition() = runTest(dispatcher) {
        val vm = newVm()
        AppGraph.walkRepository.state.value =
            WalkState(status = WalkStatus.HOLDING, current = h, anchor = h)

        vm.randomLoop(500, Random(1))

        assertEquals(h, vm.points.value.first())
        assertEquals(h, vm.points.value.last())
    }

    @Test
    fun walking_doesNothing() = runTest(dispatcher) {
        val vm = newVm()
        val messages = mutableListOf<String>()
        backgroundScope.launch { vm.snackbar.toList(messages) }
        AppGraph.walkRepository.state.value =
            WalkState(status = WalkStatus.WALKING, current = h)

        vm.randomLoop(500, Random(1))

        assertTrue(vm.points.value.isEmpty())
        assertTrue(messages.isEmpty())
    }

    @Test
    fun paused_doesNothing() = runTest(dispatcher) {
        val vm = newVm()
        val messages = mutableListOf<String>()
        backgroundScope.launch { vm.snackbar.toList(messages) }
        AppGraph.walkRepository.state.value =
            WalkState(status = WalkStatus.PAUSED, current = h)

        vm.randomLoop(500, Random(1))

        assertTrue(vm.points.value.isEmpty())
        assertTrue(messages.isEmpty())
    }

    @Test
    fun usesMyLocation_whenIdle() = runTest(dispatcher) {
        val vm = newVm()
        val other = LatLng(25.05, 121.55)
        vm.locate({ a }, { a }, addAsFirstPoint = false)
        vm.addPoint(other)

        vm.randomLoop(500, Random(1))

        assertEquals(RandomLoop.waypoints(a, 500, Random(1)), vm.points.value)
    }

    @Test
    fun emitsRecenterOnCenter() = runTest(dispatcher) {
        val vm = newVm()
        val centers = mutableListOf<LatLng>()
        backgroundScope.launch { vm.recenter.toList(centers) }
        vm.addPoint(a)

        vm.randomLoop(500, Random(1))

        assertEquals(a, centers.last())
    }
}
