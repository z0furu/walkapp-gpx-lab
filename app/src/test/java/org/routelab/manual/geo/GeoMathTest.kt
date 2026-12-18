package org.routelab.manual.geo

import org.junit.Assert.assertEquals
import org.junit.Test

class GeoMathTest {

    @Test
    fun distance_taipeiStationToTaipei101() {
        val taipeiStation = LatLng(25.0478, 121.5170)
        val taipei101 = LatLng(25.0340, 121.5645)

        val d = GeoMath.distance(taipeiStation, taipei101)

        assertEquals(5_030.0, d, 50.0)
    }

    @Test
    fun distance_samePoint_isZero() {
        val p = LatLng(25.0478, 121.5170)

        assertEquals(0.0, GeoMath.distance(p, p), 1e-6)
    }

    @Test
    fun bearing_dueNorthIs0_dueEastIs90() {
        val origin = LatLng(25.0478, 121.5170)
        val north = LatLng(25.0578, 121.5170)
        val east = LatLng(25.0478, 121.5270)

        assertEquals(0.0, GeoMath.bearing(origin, north), 0.5)
        assertEquals(90.0, GeoMath.bearing(origin, east), 0.5)
    }

    @Test
    fun offset_thenDistance_roundTrips() {
        val start = LatLng(25.0478, 121.5170)
        val moved = GeoMath.offset(start, bearingDeg = 45.0, meters = 10.0)

        val d = GeoMath.distance(start, moved)

        assertEquals(10.0, d, 0.01)
    }

    @Test
    fun angleDiff_wrapsAround() {
        assertEquals(20.0, GeoMath.angleDiff(350.0, 10.0), 1e-6)
        assertEquals(20.0, GeoMath.angleDiff(10.0, 350.0), 1e-6)
        assertEquals(180.0, GeoMath.angleDiff(0.0, 180.0), 1e-6)
        assertEquals(0.0, GeoMath.angleDiff(360.0, 0.0), 1e-6)
    }
}
