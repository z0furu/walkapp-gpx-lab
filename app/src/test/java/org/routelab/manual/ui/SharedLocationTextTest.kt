package org.routelab.manual.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SharedLocationTextTest {

    @Test
    fun selected_withoutLabel() {
        assertEquals("已選取分享的位置", SharedLocationText.selected(null))
        assertEquals("已選取分享的位置", SharedLocationText.selected("  "))
    }

    @Test
    fun selected_withLabel() {
        assertEquals("已選取：家", SharedLocationText.selected("家"))
    }

    @Test
    fun viewGeo_success() {
        val r = SharedIntent.parse("android.intent.action.VIEW", "geo:25.0339,121.5645", null, null, null)
        assertTrue(r is SharedIntentResult.Location)
        val p = (r as SharedIntentResult.Location).value.point
        assertEquals(25.0339, p.lat, 1e-6)
        assertEquals(121.5645, p.lon, 1e-6)
    }

    @Test
    fun viewGeo_failure() {
        val r = SharedIntent.parse("android.intent.action.VIEW", "geo:0,0?q=Taipei", null, null, null)
        assertEquals(SharedIntentResult.Failed, r)
    }

    @Test
    fun viewHttps_notShare() {
        val r = SharedIntent.parse("android.intent.action.VIEW", "https://example.com", null, null, null)
        assertEquals(SharedIntentResult.NotShare, r)
    }

    @Test
    fun sendText_success() {
        val r = SharedIntent.parse(
            "android.intent.action.SEND", null, "text/plain",
            "https://www.google.com/maps/@25.0330,121.5654,17z", null,
        )
        assertTrue(r is SharedIntentResult.Location)
    }

    @Test
    fun sendShortLink_failed() {
        val r = SharedIntent.parse(
            "android.intent.action.SEND", null, "text/plain", "https://maps.app.goo.gl/AbC123", null,
        )
        assertEquals(SharedIntentResult.Failed, r)
    }

    @Test
    fun main_notShare() {
        val r = SharedIntent.parse("android.intent.action.MAIN", null, null, null, null)
        assertEquals(SharedIntentResult.NotShare, r)
    }
}
