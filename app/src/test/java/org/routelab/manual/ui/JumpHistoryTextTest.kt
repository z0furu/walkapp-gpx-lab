package org.routelab.manual.ui

import org.routelab.manual.geo.Favorite
import org.routelab.manual.geo.GeoMath
import org.routelab.manual.geo.JumpHistoryEntry
import org.routelab.manual.geo.LatLng
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

class JumpHistoryTextTest {

    @Test
    fun time_formatsInZone() {
        val millis = Instant.parse("2026-12-04T18:31:00Z").toEpochMilli()
        assertEquals("12/05 02:31", JumpHistoryText.time(millis, ZoneId.of("Asia/Taipei")))
    }

    @Test
    fun label_nearbyFavorite_usesName() {
        val home = Favorite(
            id = 1L,
            name = "家",
            point = LatLng(25.033, 121.5654),
            createdAtMillis = 1000L,
        )
        val entry = JumpHistoryEntry(
            point = LatLng(25.03301, 121.5654),
            atMillis = 2000L,
        )

        assertEquals("家", JumpHistoryText.favoriteName(entry, listOf(home)))
        assertEquals("家", JumpHistoryText.label(entry, listOf(home)))
    }

    @Test
    fun favoriteName_multipleNearby_picksNearest() {
        val origin = LatLng(25.033, 121.5654)
        val farther = Favorite(
            id = 1L,
            name = "較遠",
            point = GeoMath.offset(origin, 0.0, 4.0),
            createdAtMillis = 1000L,
        )
        val nearer = Favorite(
            id = 2L,
            name = "較近",
            point = GeoMath.offset(origin, 0.0, 1.5),
            createdAtMillis = 1000L,
        )
        val entry = JumpHistoryEntry(point = origin, atMillis = 2000L)

        assertEquals("較近", JumpHistoryText.favoriteName(entry, listOf(farther, nearer)))
        assertEquals("較近", JumpHistoryText.label(entry, listOf(farther, nearer)))
    }

    @Test
    fun label_noNearbyFavorite_usesCoords() {
        val far = Favorite(
            id = 1L,
            name = "公司",
            point = LatLng(25.043, 121.5654),
            createdAtMillis = 1000L,
        )
        val entry = JumpHistoryEntry(
            point = LatLng(25.033, 121.5654),
            atMillis = 2000L,
        )

        assertNull(JumpHistoryText.favoriteName(entry, listOf(far)))
        assertEquals("25.03300, 121.56540", JumpHistoryText.label(entry, listOf(far)))

        assertNull(JumpHistoryText.favoriteName(entry, emptyList()))
        assertEquals("25.03300, 121.56540", JumpHistoryText.label(entry, emptyList()))
    }

    @Test
    fun favoriteName_sixMeters_returnsNull() {
        val origin = LatLng(25.033, 121.5654)
        val boundary = Favorite(
            id = 1L,
            name = "邊界外",
            point = LatLng(25.033054, 121.5654),
            createdAtMillis = 1000L,
        )
        val entry = JumpHistoryEntry(point = origin, atMillis = 2000L)

        assertNull(JumpHistoryText.favoriteName(entry, listOf(boundary)))
        assertEquals("25.03300, 121.56540", JumpHistoryText.label(entry, listOf(boundary)))
    }

    @Test
    fun favoriteName_justUnderFiveMeters_returnsName() {
        val origin = LatLng(25.033, 121.5654)
        val inside = Favorite(
            id = 1L,
            name = "邊界內",
            point = GeoMath.offset(origin, 0.0, 4.9),
            createdAtMillis = 1000L,
        )
        val entry = JumpHistoryEntry(point = origin, atMillis = 2000L)

        assertEquals("邊界內", JumpHistoryText.favoriteName(entry, listOf(inside)))
        assertEquals("邊界內", JumpHistoryText.label(entry, listOf(inside)))
    }

    @Test
    fun favoriteName_justOverFiveMeters_returnsNull() {
        val origin = LatLng(25.033, 121.5654)
        val outside = Favorite(
            id = 1L,
            name = "邊界外",
            point = GeoMath.offset(origin, 0.0, 5.1),
            createdAtMillis = 1000L,
        )
        val entry = JumpHistoryEntry(point = origin, atMillis = 2000L)

        assertNull(JumpHistoryText.favoriteName(entry, listOf(outside)))
        assertEquals("25.03300, 121.56540", JumpHistoryText.label(entry, listOf(outside)))
    }

    @Test
    fun messages() {
        assertEquals("還沒有瞬移紀錄。跳轉過的位置會自動出現在這裡。", JumpHistoryText.empty())
        assertEquals("清除全部瞬移歷史？", JumpHistoryText.confirmClear())
    }
}
