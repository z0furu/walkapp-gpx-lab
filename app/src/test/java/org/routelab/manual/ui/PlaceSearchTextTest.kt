package org.routelab.manual.ui

import org.routelab.manual.geo.GeoMath
import org.routelab.manual.geo.LatLng
import org.routelab.manual.geo.Place
import org.junit.Assert.assertEquals
import org.junit.Test

class PlaceSearchTextTest {

    @Test
    fun subtitle_withCurrent_appendsDistance() {
        val from = LatLng(25.0, 121.5)
        val place = Place(
            name = "台北 101",
            address = "台北市信義區市府路 45 號",
            point = GeoMath.offset(from, 0.0, 350.0),
        )
        assertEquals(
            "台北市信義區市府路 45 號 · 距目前 350 m",
            PlaceSearchText.subtitle(place, from),
        )
    }

    @Test
    fun subtitle_noCurrent_onlyAddress() {
        val place = Place(
            name = "台北 101",
            address = "台北市信義區市府路 45 號",
            point = LatLng(25.033964, 121.564468),
        )
        assertEquals(
            "台北市信義區市府路 45 號",
            PlaceSearchText.subtitle(place, null),
        )
    }

    @Test
    fun subtitle_blankAddressWithCurrent_onlyDistance() {
        val from = LatLng(25.0, 121.5)
        val place = Place(
            name = "台北 101",
            address = "",
            point = GeoMath.offset(from, 0.0, 350.0),
        )
        assertEquals(
            "距目前 350 m",
            PlaceSearchText.subtitle(place, from),
        )
    }

    @Test
    fun constants_matchCopy() {
        assertEquals("跳到座標或地點", PlaceSearchText.TITLE)
        assertEquals("輸入座標或地名", PlaceSearchText.HINT)
        assertEquals("找不到符合的地點", PlaceSearchText.NO_RESULT)
        assertEquals("搜尋失敗，請檢查網路後再試", PlaceSearchText.FAILED)
    }
}
