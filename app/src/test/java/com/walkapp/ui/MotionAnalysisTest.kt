package com.walkapp.ui

import org.junit.Assert.*
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin

class MotionAnalysisTest {
    @Test
    fun multiAxisOscillationCountsOnceAndFrequencyExpires() {
        for (hz in 1..2) {
            val analysis = MotionAnalysis()
            for (ms in 0L..6000L step 20L) {
                val v = (2 * sin(2 * PI * hz * ms / 1000)).toFloat()
                analysis.add(ms, floatArrayOf(v, v / 2, 9.81f + v / 3))
            }
            val active = analysis.snapshot()
            assertEquals(6 * hz - 1, active.cycles)
            assertEquals(hz.toDouble(), active.hz!!, 0.05)
            assertEquals(2000L, active.points.first().ms)
            for (ms in 6020L..9000L step 20L) analysis.add(ms, floatArrayOf(0f, 0f, 9.81f))
            assertNull(analysis.snapshot().hz)
            assertEquals(active.cycles, analysis.snapshot().cycles)
        }
    }

    @Test
    fun noiseInvalidSamplesAndGapsDoNotCompleteCycles() {
        val analysis = MotionAnalysis()
        for (ms in 0L..1000L step 20L) {
            analysis.add(ms, floatArrayOf(9.8f, if (ms % 40 == 0L) 0.1f else -0.1f, 0f))
        }
        assertNull(analysis.add(1020, floatArrayOf(Float.NaN, 0f, 0f)))
        assertNull(analysis.add(1020, floatArrayOf(1f)))
        analysis.add(1040, floatArrayOf(9.8f, 0f, 3f))
        analysis.add(1200, floatArrayOf(9.8f, 0f, -3f))
        analysis.add(2100, floatArrayOf(9.8f, 0f, 3f))
        assertEquals(0, analysis.snapshot().cycles)
        assertNull(analysis.snapshot().hz)
    }
}
