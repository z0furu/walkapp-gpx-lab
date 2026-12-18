package org.routelab.manual.route

import org.routelab.manual.geo.GeoMath
import org.routelab.manual.geo.LatLng
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class RouteTest {

    private val origin = LatLng(25.0478, 121.5170)

    @Test
    fun positionAt_midpointOfStraightSegment() {
        val end = GeoMath.offset(origin, bearingDeg = 90.0, meters = 100.0)
        val route = Route(listOf(origin, end))

        val mid = route.positionAt(50.0)

        assertEquals(50.0, GeoMath.distance(origin, mid.latLng), 0.1)
        assertEquals(90.0, mid.bearing, 0.5)
    }

    @Test
    fun positionAt_clampsBeyondEnd() {
        val end = GeoMath.offset(origin, bearingDeg = 90.0, meters = 100.0)
        val route = Route(listOf(origin, end))

        val pos = route.positionAt(route.totalLength + 10.0)

        assertEquals(end, pos.latLng)
    }

    @Test
    fun positionAt_clampsBeforeStart() {
        val end = GeoMath.offset(origin, bearingDeg = 90.0, meters = 100.0)
        val route = Route(listOf(origin, end))

        val pos = route.positionAt(-10.0)

        assertEquals(origin, pos.latLng)
        assertEquals(90.0, pos.bearing, 0.5)
    }

    @Test
    fun maxTurnAhead_detects90DegreeCorner() {
        val north = GeoMath.offset(origin, bearingDeg = 0.0, meters = 20.0)
        val east = GeoMath.offset(north, bearingDeg = 90.0, meters = 20.0)
        val route = Route(listOf(origin, north, east))

        assertEquals(90.0, route.maxTurnAhead(distanceAlong = 15.0, lookahead = 8.0), 1.0)
        assertEquals(0.0, route.maxTurnAhead(distanceAlong = 5.0, lookahead = 8.0), 1e-6)
    }

    @Test
    fun maxTurnAhead_skipsZeroLengthSegmentAtCorner() {
        val north = GeoMath.offset(origin, bearingDeg = 0.0, meters = 20.0)
        val east = GeoMath.offset(north, bearingDeg = 90.0, meters = 20.0)
        val route = Route(listOf(origin, north, north, east))

        assertEquals(90.0, route.maxTurnAhead(distanceAlong = 15.0, lookahead = 8.0), 1.0)
    }

    @Test
    fun zeroLengthRoute_positionAtReturnsStart() {
        val route = Route(listOf(origin, origin))

        assertEquals(0.0, route.totalLength, 1e-6)
        assertEquals(origin, route.positionAt(0.0).latLng)
        assertEquals(0.0, route.positionAt(0.0).bearing, 1e-6)
        assertEquals(0.0, route.maxTurnAhead(0.0, 8.0), 1e-6)
    }

    @Test
    fun singlePointRoute_positionAtReturnsPoint() {
        val route = Route(listOf(origin))

        assertEquals(0.0, route.totalLength, 1e-6)
        assertEquals(origin, route.positionAt(5.0).latLng)
        assertEquals(0.0, route.positionAt(5.0).bearing, 1e-6)
        assertEquals(0.0, route.maxTurnAhead(0.0, 8.0), 1e-6)
    }

    @Test(expected = IllegalArgumentException::class)
    fun emptyPoints_throwsIllegalArgumentException() {
        Route(emptyList())
    }

    @Test
    fun pingPong_alreadyLongEnough_returnsSameLength() {
        val end = GeoMath.offset(origin, bearingDeg = 90.0, meters = 100.0)
        val route = Route(listOf(origin, end))

        val extended = route.pingPong(minLength = 50.0)

        assertSame(route, extended)
        assertSame(route, route.pingPong(minLength = route.totalLength))
    }

    @Test
    fun pingPong_extendsByReversing() {
        val end = GeoMath.offset(origin, bearingDeg = 90.0, meters = 100.0)
        val route = Route(listOf(origin, end))

        val extended = route.pingPong(minLength = 250.0)

        assertEquals(listOf(origin, end, origin, end), extended.points)
        assertEquals(3.0 * route.totalLength, extended.totalLength, 1e-6)
        val outbound = extended.positionAt(50.0).latLng
        val inbound = extended.positionAt(150.0).latLng
        assertTrue(GeoMath.distance(outbound, inbound) < 0.5)
        assertEquals(origin, extended.points.first())
    }

    @Test
    fun pingPong_multiPointRoute() {
        val b = GeoMath.offset(origin, bearingDeg = 0.0, meters = 50.0)
        val c = GeoMath.offset(b, bearingDeg = 90.0, meters = 50.0)
        val route = Route(listOf(origin, b, c))
        val minLength = 3.0 * route.totalLength

        val extended = route.pingPong(minLength)

        assertEquals(listOf(origin, b, c, b, origin, b, c), extended.points)
        assertTrue(GeoMath.distance(c, extended.positionAt(route.totalLength).latLng) < 0.1)
        assertTrue(extended.totalLength >= minLength)
        assertEquals(3.0 * route.totalLength, extended.totalLength, 1e-6)
    }

    @Test
    fun pingPong_zeroLength_returnsSelf() {
        val route = Route(listOf(origin))

        val extended = route.pingPong(minLength = 100.0)

        assertSame(route, extended)
        assertEquals(0.0, extended.totalLength, 1e-6)
    }
}
