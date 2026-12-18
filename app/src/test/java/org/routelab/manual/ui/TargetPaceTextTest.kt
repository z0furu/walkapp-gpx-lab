package org.routelab.manual.ui

import org.routelab.manual.walk.PaceClamp
import org.routelab.manual.walk.PacePlan
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TargetPaceTextTest {

    @Test
    fun parseSteps_validatesRangeAndFormat() {
        assertNull(TargetPaceText.parseSteps("99"))
        assertEquals(100L, TargetPaceText.parseSteps("100"))
        assertEquals(30000L, TargetPaceText.parseSteps("30000"))
        assertNull(TargetPaceText.parseSteps("30001"))
        assertNull(TargetPaceText.parseSteps(""))
        assertNull(TargetPaceText.parseSteps("abc"))
    }

    @Test
    fun parseMinutes_validatesRangeAndFormat() {
        assertNull(TargetPaceText.parseMinutes("0"))
        assertEquals(1, TargetPaceText.parseMinutes("1"))
        assertEquals(600, TargetPaceText.parseMinutes("600"))
        assertNull(TargetPaceText.parseMinutes("601"))
        assertNull(TargetPaceText.parseMinutes(""))
        assertNull(TargetPaceText.parseMinutes("abc"))
    }

    @Test
    fun preview_withMultipleLaps_includesLapsSuffix() {
        val plan = PacePlan(
            speed = 1.12,
            rawSpeed = 1.12,
            clamp = PaceClamp.NONE,
            estimatedMinutes = 30.0,
            distance = 2310.0,
            laps = 1.9,
        )
        assertEquals(
            "速度 1.12 m/s · 預估 30 分 · 需走 2.31 km（來回約 1.9 趟）",
            TargetPaceText.preview(plan),
        )
    }

    @Test
    fun preview_withAtMostOneLap_omitsLapsSuffix() {
        val singleLap = PacePlan(
            speed = 1.12,
            rawSpeed = 1.12,
            clamp = PaceClamp.NONE,
            estimatedMinutes = 30.0,
            distance = 2310.0,
            laps = 1.0,
        )
        assertEquals(
            "速度 1.12 m/s · 預估 30 分 · 需走 2.31 km",
            TargetPaceText.preview(singleLap),
        )

        val partialLap = singleLap.copy(laps = 0.6)
        assertEquals(
            "速度 1.12 m/s · 預估 30 分 · 需走 2.31 km",
            TargetPaceText.preview(partialLap),
        )
    }

    @Test
    fun preview_usesClampedSpeedNotRawSpeed() {
        val plan = PacePlan(
            speed = 1.5,
            rawSpeed = Double.POSITIVE_INFINITY,
            clamp = PaceClamp.TOO_FAST,
            estimatedMinutes = 78.4,
            distance = 6300.0,
            laps = 2.5,
        )
        assertEquals(
            "速度 1.50 m/s · 預估 78 分 · 需走 6.30 km（來回約 2.5 趟）",
            TargetPaceText.preview(plan),
        )
    }

    @Test
    fun warning_formatsByClamp() {
        val base = PacePlan(
            speed = 1.0,
            rawSpeed = 1.0,
            clamp = PaceClamp.NONE,
            estimatedMinutes = 30.0,
            distance = 2000.0,
            laps = 1.0,
        )
        assertNull(TargetPaceText.warning(base))
        assertEquals(
            "時間太短，最快約需 43 分",
            TargetPaceText.warning(base.copy(clamp = PaceClamp.TOO_FAST, estimatedMinutes = 42.6)),
        )
        assertEquals(
            "時間較長，約 12 分就會走完",
            TargetPaceText.warning(base.copy(clamp = PaceClamp.TOO_SLOW, estimatedMinutes = 12.4)),
        )
    }

    @Test
    fun walking_formatsStepsAndSpeed() {
        assertEquals(
            "這趟 1234 / 3000 步 · 速度 1.10 m/s",
            TargetPaceText.walking(1234L, 3000L, 1.1),
        )
    }
}
