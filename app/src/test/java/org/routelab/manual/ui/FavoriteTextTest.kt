package org.routelab.manual.ui

import org.routelab.manual.geo.LatLng
import org.junit.Assert.assertEquals
import org.junit.Test

class FavoriteTextTest {

    @Test
    fun coords_formatsToFiveDecimals() {
        assertEquals("25.03300, 121.56540", FavoriteText.coords(LatLng(25.033, 121.5654)))
        assertEquals("-33.86880, 151.20930", FavoriteText.coords(LatLng(-33.8688, 151.2093)))
    }

    @Test
    fun defaultName_matchesCoords() {
        val point = LatLng(25.033, 121.5654)
        assertEquals(FavoriteText.coords(point), FavoriteText.defaultName(point))
    }

    @Test
    fun messages_matchExactCopy() {
        assertEquals("已加入收藏：家", FavoriteText.added("家"))
        assertEquals("收藏已滿（最多 50 個）", FavoriteText.full())
        assertEquals("這個位置已經收藏過了", FavoriteText.duplicate())
        assertEquals("刪除「家」？", FavoriteText.confirmDelete("家"))
        assertEquals("還沒有收藏。點地圖選一個點，再按「☆ 收藏」。", FavoriteText.empty())
        assertEquals("已瞬移到：家", FavoriteText.shortcutJumped("家"))
    }
}
