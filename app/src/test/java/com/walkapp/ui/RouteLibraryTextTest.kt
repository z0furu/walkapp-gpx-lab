package com.walkapp.ui

import com.walkapp.route.GpxParser
import org.junit.Assert.assertEquals
import org.junit.Test

class RouteLibraryTextTest {
    @Test
    fun imported_showsDistanceAndRetainedPoints() {
        assertEquals("已匯入 GPX（1.23 km） · 保留 4 個點", RouteLibraryText.imported(1234.0, 4))
    }

    @Test
    fun messages() {
        assertEquals("已匯入 GPX（1.23 km）", RouteLibraryText.imported(1234.0))
        assertEquals("匯入 GPX 失敗：不是 GPX 檔", RouteLibraryText.importError(GpxParser.Reason.NOT_GPX))
        assertEquals("已載入「河堤」（0.50 km）", RouteLibraryText.loaded("河堤", 500.0))
        assertEquals("2.00 km · 3 個點", RouteLibraryText.subtitle(2000.0, 3))
        assertEquals("最多存 20 條路線，請先刪除不用的", RouteLibraryText.full())
    }
}
