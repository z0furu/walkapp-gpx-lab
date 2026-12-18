package org.routelab.manual.ui

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.ZoneId

class GpxExportTextTest {

    // 2026-12-11T02:15:00Z = 10:15 台北
    private val time = 1_796_955_300_000L

    @Test
    fun fileName_usesZone() {
        assertEquals("routelab-route-20261211-1015.gpx", GpxExportText.fileName(time, ZoneId.of("Asia/Taipei")))
        assertEquals("routelab-route-20261211-0215.gpx", GpxExportText.fileName(time, ZoneId.of("UTC")))
    }

    @Test
    fun trackName() {
        assertEquals("WalkApp GPX Lab 路線 1.23 km", GpxExportText.trackName(1234.5))
    }

    @Test
    fun exported() {
        assertEquals("已匯出 GPX（0.05 km）", GpxExportText.exported(50.0))
    }

    @Test
    fun constants() {
        assertEquals("匯出 GPX", GpxExportText.BUTTON)
        assertEquals("application/gpx+xml", GpxExportText.MIME)
        assertEquals("匯出 GPX 失敗", GpxExportText.FAILED)
    }
}
