package com.walkapp.ui

import com.walkapp.auto.DailyRoute
import com.walkapp.geo.GeoMath
import com.walkapp.geo.LatLng
import com.walkapp.route.Route
import org.junit.Assert.assertEquals
import org.junit.Test

class DailyRouteTextTest {

    @Test
    fun status_null() {
        assertEquals("每日路線：未設定", DailyRouteText.status(null))
    }

    @Test
    fun status_set() {
        val start = LatLng(0.0478, 0.0170)
        val end = GeoMath.offset(start, 0.0, 1234.5)
        val daily = DailyRoute(
            waypoints = listOf(start, end),
            route = Route(listOf(start, end)),
            savedAtMillis = 0L,
        )
        assertEquals("每日路線：已設定 1.23 km", DailyRouteText.status(daily))
    }

    @Test
    fun saved() {
        assertEquals("已設為每日路線（1.23 km）", DailyRouteText.saved(1234.5))
    }
}
