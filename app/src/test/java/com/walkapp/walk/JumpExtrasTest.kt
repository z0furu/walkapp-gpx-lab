package com.walkapp.walk

import android.content.Intent
import com.walkapp.geo.LatLng
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class JumpExtrasTest {
    private fun parse(lat: Double, lon: Double) =
        Intent().putExtra("lat", lat).putExtra("lon", lon).jumpCoordinates()

    @Test
    fun acceptsClosedRanges() {
        for (point in listOf(LatLng(0.0, 0.0), LatLng(-90.0, 180.0), LatLng(90.0, -180.0))) {
            assertEquals(point, parse(point.lat, point.lon))
        }
    }

    @Test
    fun rejectsIncompleteWrongTypeAndOutOfRange() {
        assertFalse(Intent().hasJumpCoordinates())
        for (key in listOf("lat", "lon")) {
            val single = Intent().putExtra(key, 0.0)
            assertTrue(single.hasJumpCoordinates())
            assertNull(single.jumpCoordinates())
            assertNull(Intent().putExtra("lat", 0.0).putExtra("lon", 0.0).putExtra(key, 0f).jumpCoordinates())
        }
        for (value in listOf(Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY, -181.0, 181.0)) {
            assertNull(parse(value, 0.0))
            assertNull(parse(0.0, value))
        }
        assertNull(parse(-90.01, 0.0))
        assertNull(parse(90.01, 0.0))
    }
}
