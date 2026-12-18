package org.routelab.manual.walk

import org.routelab.manual.geo.GeoMath
import org.routelab.manual.geo.LatLng
import org.routelab.manual.route.Route
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class WalkSimulatorTest {

    private val origin = LatLng(25.0478, 121.5170)

    private fun straight(meters: Double) =
        Route(listOf(origin, GeoMath.offset(origin, 90.0, meters)))

    private fun lRoute(): Route {
        val corner = GeoMath.offset(origin, 0.0, 50.0)
        return Route(listOf(origin, corner, GeoMath.offset(corner, 90.0, 50.0)))
    }

    @Test
    fun oneMinuteDistanceMatchesSpeed() {
        val sim = WalkSimulator(straight(1000.0), Random(42))
        var last = sim.step(1.0, 0.9, true)
        repeat(59) { last = sim.step(1.0, 0.9, true) }
        assertEquals(54.0, last.distanceAlong, 54.0 * 0.15)
    }

    @Test
    fun adjacentStepDisplacementBounded() {
        val sim = WalkSimulator(straight(1000.0), Random(42))
        var prev = sim.step(1.0, 0.9, true)
        repeat(300) {
            val s = sim.step(1.0, 0.9, true)
            assertTrue(GeoMath.distance(prev.latLng, s.latLng) <= 0.9 * 1.15 + 0.3 + 1e-6)
            prev = s
        }
    }

    @Test
    fun adjacentStepDisplacementBounded_onLRoute() {
        val sim = WalkSimulator(lRoute(), Random(42))
        var prev = sim.step(1.0, 0.9, true)
        var steps = 0
        while (!prev.arrived && steps++ < 10_000) {
            val s = sim.step(1.0, 0.9, true)
            assertTrue(
                "displacement ${GeoMath.distance(prev.latLng, s.latLng)}",
                GeoMath.distance(prev.latLng, s.latLng) <= 0.9 * 1.15 + 0.3 + 1e-6,
            )
            prev = s
        }
        assertTrue(prev.arrived)
    }

    @Test
    fun speedVaries() {
        val sim = WalkSimulator(straight(1000.0), Random(42))
        val speeds = List(60) { sim.step(1.0, 0.9, true).speed }.toSet()
        assertTrue(speeds.size > 1)
    }

    @Test
    fun slowsBeforeCorner() {
        val route = lRoute()
        val sim = WalkSimulator(route, Random(42))
        val straightSpeeds = mutableListOf<Double>()
        val cornerSpeeds = mutableListOf<Double>()
        var s = sim.step(1.0, 0.9, true)
        while (!s.arrived) {
            val d = s.distanceAlong
            if (d <= 40.0) straightSpeeds += s.speed
            if (d in 42.0..50.0) cornerSpeeds += s.speed
            s = sim.step(1.0, 0.9, true)
        }
        assertTrue(cornerSpeeds.isNotEmpty())
        assertTrue(cornerSpeeds.average() < straightSpeeds.average() * 0.85)
    }

    @Test
    fun pausedDoesNotAdvance() {
        val sim = WalkSimulator(straight(1000.0), Random(42))
        repeat(5) { sim.step(1.0, 0.9, true) }
        val before = sim.step(1.0, 0.9, false).distanceAlong
        repeat(10) {
            val s = sim.step(1.0, 0.9, false)
            assertEquals(before, s.distanceAlong, 0.0)
            assertEquals(0.0, s.speed, 0.0)
        }
    }

    @Test
    fun arrivesAndStays() {
        val route = straight(10.0)
        val sim = WalkSimulator(route, Random(42))
        var s = sim.step(1.0, 0.9, true)
        var n = 0
        while (!s.arrived && n++ < 100) s = sim.step(1.0, 0.9, true)
        assertTrue(s.arrived)
        assertEquals(0.0, s.remaining, 0.0)
        repeat(20) {
            s = sim.step(1.0, 0.9, true)
            assertTrue(s.arrived)
            assertTrue(GeoMath.distance(s.latLng, route.points.last()) <= 1.5 + 1e-6)
        }
    }

    @Test
    fun zeroLengthRoute_arrivesImmediately() {
        val sim = WalkSimulator(Route(listOf(origin, origin)), Random(42))
        assertTrue(sim.step(1.0, 0.9, true).arrived)
    }

    @Test
    fun speedChangeMidWalk_appliesNextStep() {
        val sim = WalkSimulator(straight(1000.0), Random(42))
        var prev = sim.step(1.0, 0.5, true)
        repeat(9) { prev = sim.step(1.0, 0.5, true) }
        val before = prev.distanceAlong
        val s1 = sim.step(1.0, 0.5, true)
        val d1 = s1.distanceAlong - before
        val s2 = sim.step(1.0, 1.5, true)
        val d2 = s2.distanceAlong - s1.distanceAlong
        assertTrue(d2 > d1)
        assertFalse(s2.arrived)
    }

    @Test
    fun arrivesAfterCornerNearEnd_staysWithin1_5m() {
        val corner = GeoMath.offset(origin, 0.0, 20.0)
        val route = Route(listOf(origin, corner, GeoMath.offset(corner, 90.0, 3.0)))
        val sim = WalkSimulator(route, Random(42))
        var s = sim.step(1.0, 0.9, true)
        var n = 0
        while (!s.arrived && n++ < 1000) s = sim.step(1.0, 0.9, true)
        assertTrue(s.arrived)
        val end = route.points.last()
        assertTrue(GeoMath.distance(s.latLng, end) <= 1.5 + 1e-6)
        repeat(50) {
            s = sim.step(1.0, 0.9, false)
            val d = GeoMath.distance(s.latLng, end)
            assertTrue("distance $d", d <= 1.5 + 1e-6)
        }
    }
}
