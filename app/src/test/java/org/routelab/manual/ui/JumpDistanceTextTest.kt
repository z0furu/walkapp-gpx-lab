package org.routelab.manual.ui

import org.routelab.manual.geo.LatLng
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class JumpDistanceTextTest {

    @Test
    fun format_boundaries() {
        assertEquals("0 m", JumpDistanceText.format(0.0))
        assertEquals("350 m", JumpDistanceText.format(350.4))
        assertEquals("999 m", JumpDistanceText.format(999.4))
        assertEquals("1.0 km", JumpDistanceText.format(999.6))
        assertEquals("1.0 km", JumpDistanceText.format(1000.0))
        assertEquals("12.3 km", JumpDistanceText.format(12_345.0))
        assertEquals("99.9 km", JumpDistanceText.format(99_940.0))
        assertEquals("100 km", JumpDistanceText.format(100_000.0))
        assertEquals("125 km", JumpDistanceText.format(125_400.0))
    }

    @Test
    fun between_nullFrom_returnsNull() {
        assertNull(JumpDistanceText.between(null, LatLng(25.0, 121.0)))
    }

    @Test
    fun between_computesMeters() {
        val d = JumpDistanceText.between(LatLng(25.0, 121.0), LatLng(25.01, 121.0))!!
        assertEquals(1112.0, d, 2.0)
    }

    @Test
    fun fromCurrent_nullFrom_returnsNull() {
        assertNull(JumpDistanceText.fromCurrent(null, LatLng(25.0, 121.0)))
    }

    @Test
    fun fromCurrent_formats() {
        assertEquals("距目前 1.1 km", JumpDistanceText.fromCurrent(LatLng(25.0, 121.0), LatLng(25.01, 121.0)))
    }

    @Test
    fun jumped_nullBoth_returnsNull() {
        assertNull(JumpDistanceText.jumped(null, null))
    }

    @Test
    fun jumped_distanceOnly() {
        assertEquals("已瞬移 12.3 km", JumpDistanceText.jumped(12_345.0, null))
    }

    @Test
    fun jumped_labelOnly() {
        assertEquals("已瞬移到：家", JumpDistanceText.jumped(null, "家"))
    }

    @Test
    fun jumped_labelAndDistance() {
        assertEquals("已瞬移到：家（350 m）", JumpDistanceText.jumped(350.0, "家"))
    }
}
