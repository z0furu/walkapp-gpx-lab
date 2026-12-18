package org.routelab.manual.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AltitudeTextTest {

    @Test
    fun parse_validInputs_returnsMeters() {
        assertEquals(350.0, AltitudeText.parse("350")!!, 0.0)
        assertEquals(350.0, AltitudeText.parse("  350 ")!!, 0.0)
        assertEquals(-50.5, AltitudeText.parse("-50.5")!!, 0.0)
        assertEquals(9000.0, AltitudeText.parse("9000")!!, 0.0)
        assertEquals(-100.0, AltitudeText.parse("-100")!!, 0.0)
    }

    @Test
    fun parse_invalidInputs_returnsNull() {
        assertNull(AltitudeText.parse(""))
        assertNull(AltitudeText.parse("abc"))
        assertNull(AltitudeText.parse("9000.1"))
        assertNull(AltitudeText.parse("-101"))
        assertNull(AltitudeText.parse("NaN"))
        assertNull(AltitudeText.parse("1e5"))
    }

    @Test
    fun format_formatsWholeAndDecimalMeters() {
        assertEquals("20", AltitudeText.format(20.0))
        assertEquals("350.5", AltitudeText.format(350.5))
        assertEquals("12.3", AltitudeText.format(12.34))
    }

    @Test
    fun messages_matchExactCopy() {
        assertEquals("模擬海拔", AltitudeText.title())
        assertEquals(
            "模擬位置的基準海拔（公尺），實際送出時會加上 ±2 m 的自然起伏。",
            AltitudeText.hint(),
        )
        assertEquals("請輸入 -100～9000 之間的數字", AltitudeText.error())
    }
}
