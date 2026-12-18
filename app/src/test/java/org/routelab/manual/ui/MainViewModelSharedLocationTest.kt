package org.routelab.manual.ui

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.routelab.manual.AppGraph
import org.routelab.manual.geo.LatLng
import org.routelab.manual.geo.SharedLocation
import org.routelab.manual.walk.WalkState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** MainViewModel：分享進來的位置只選點，不跳。 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class MainViewModelSharedLocationTest {

    private val dispatcher = UnconfinedTestDispatcher()
    private val s = SharedLocation(LatLng(25.0339, 121.5645), "家")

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
    fun onSharedLocation_thenConsume() {
        val vm = newVm()
        vm.onSharedLocation(s)
        assertEquals(s, vm.sharedLocation.value)
        vm.consumeSharedLocation()
        assertNull(vm.sharedLocation.value)
    }

    @Test
    fun failed_isKeptAsStateWithoutSnackbarCollector() {
        val vm = newVm()
        vm.onSharedLocationFailed()
        assertEquals(true, vm.sharedLocationFailed.value)
        vm.consumeSharedLocationFailed()
        assertEquals(false, vm.sharedLocationFailed.value)
    }

    @Test
    fun onSharedLocation_doesNotChangePointsOrHistory() {
        val vm = newVm()
        val pointsBefore = vm.points.value
        val historyBefore = vm.jumpHistory.value
        vm.onSharedLocation(s)
        assertEquals(pointsBefore, vm.points.value)
        assertEquals(historyBefore, vm.jumpHistory.value)
    }
}
