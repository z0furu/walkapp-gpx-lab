package org.routelab.manual.ui

import org.routelab.manual.geo.LatLng
import org.routelab.manual.route.PlannedRoute
import org.routelab.manual.route.Route
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class RoutePlanningCoordinatorTest {
    private fun p(i: Int) = LatLng(25.0 + i * 0.001, 121.5)

    @Test
    fun rapidEdits_planningStaysTrueUntilLatestPlanFinishes_andStaleRouteNeverExposed() = runTest {
        val gates = mutableListOf<CompletableDeferred<Unit>>()
        val coordinator = RoutePlanningCoordinator(
            scope = this,
            plan = { pts ->
                val g = CompletableDeferred<Unit>().also { gates.add(it) }
                g.await()
                PlannedRoute(Route(pts), isFallback = false)
            },
            onFallback = {},
        )
        coordinator.schedule(listOf(p(0), p(1)), 500)
        advanceTimeBy(600)
        runCurrent()
        assertEquals(1, gates.size)
        assertTrue(coordinator.planning.value)

        // 第一次規劃仍在進行時再加一點
        coordinator.schedule(listOf(p(0), p(1), p(2)), 500)
        runCurrent()
        assertTrue(coordinator.planning.value)
        assertNull(coordinator.plannedRoute.value)

        gates[0].complete(Unit) // 過期規劃完成也不能影響狀態
        runCurrent()
        assertTrue(coordinator.planning.value)
        assertNull(coordinator.plannedRoute.value)

        advanceTimeBy(600)
        runCurrent()
        assertEquals(2, gates.size)
        assertTrue(coordinator.planning.value)
        assertNull(coordinator.plannedRoute.value)

        gates[1].complete(Unit)
        runCurrent()
        assertTrue(!coordinator.planning.value)
        assertEquals(3, coordinator.plannedRoute.value!!.route.points.size)
    }

    @Test
    fun fewerThanTwoPoints_clearsRoute() = runTest {
        val coordinator = RoutePlanningCoordinator(
            scope = this,
            plan = { PlannedRoute(Route(it), false) },
            onFallback = {},
        )
        coordinator.schedule(listOf(p(0), p(1)), 0)
        runCurrent()
        assertNotNull(coordinator.plannedRoute.value)
        coordinator.schedule(listOf(p(0)), 500)
        assertNull(coordinator.plannedRoute.value)
        assertTrue(!coordinator.planning.value)
    }

    @Test
    fun fallback_notifies() = runTest {
        var n = 0
        val coordinator = RoutePlanningCoordinator(
            scope = this,
            plan = { PlannedRoute(Route(it), true) },
            onFallback = { n++ },
        )
        coordinator.schedule(listOf(p(0), p(1)), 0)
        runCurrent()
        assertEquals(1, n)
    }

    @Test
    fun setFixed_cancelsInFlightPlan_andExposesGivenRoute() = runTest {
        val gate = CompletableDeferred<Unit>()
        val coordinator = RoutePlanningCoordinator(
            scope = this,
            plan = { pts ->
                gate.await()
                PlannedRoute(Route(pts), isFallback = true)
            },
            onFallback = {},
        )
        coordinator.schedule(listOf(p(0), p(1)), 0)
        runCurrent()
        assertTrue(coordinator.planning.value)

        val fixed = PlannedRoute(Route(listOf(p(5), p(6), p(7))), isFallback = false)
        coordinator.setFixed(fixed)
        assertTrue(!coordinator.planning.value)
        assertEquals(fixed, coordinator.plannedRoute.value)

        gate.complete(Unit) // 被取消的規劃不能蓋掉載入的路線
        runCurrent()
        assertEquals(fixed, coordinator.plannedRoute.value)
        assertTrue(!coordinator.planning.value)
    }
}
