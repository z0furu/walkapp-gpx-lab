package org.routelab.manual.walk

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.random.Random

class AltitudeNoiseTest {

    @Test
    fun drift_staysWithinTwoMeters() {
        val noise = AltitudeNoise(Random(42))
        repeat(1_000) {
            val fix = noise.next(350.0, 1.0, 5f)
            assertTrue(
                "altitude out of range: ${fix.altitude}",
                fix.altitude in 348.0..352.0,
            )
        }
    }

    @Test
    fun step_isBounded() {
        val noise = AltitudeNoise(Random(42))
        var prev = noise.next(350.0, 1.0, 5f).altitude
        repeat(1_000) {
            val curr = noise.next(350.0, 1.0, 5f).altitude
            val delta = abs(curr - prev)
            assertTrue("step too large: $delta", delta <= 0.15 + 1e-9)
            prev = curr
        }
    }

    @Test
    fun largeDt_isCapped() {
        val noise = AltitudeNoise(Random(42))
        val first = noise.next(350.0, 1.0, 5f)
        val second = noise.next(350.0, 1000.0, 5f)
        val delta = abs(second.altitude - first.altitude)
        assertTrue("capped step too large: $delta", delta <= 0.75 + 1e-9)
    }

    @Test
    fun negativeDt_treatedAsZero() {
        val noise = AltitudeNoise(Random(42))
        val first = noise.next(350.0, 1.0, 5f)
        val second = noise.next(350.0, -3.0, 5f)
        val delta = abs(second.altitude - first.altitude)
        assertTrue("negative dt moved altitude by: $delta", delta <= 1e-9)
    }

    @Test
    fun baseChange_appliesImmediately() {
        val noise = AltitudeNoise(Random(42))
        noise.next(20.0, 1.0, 5f)
        val fix = noise.next(500.0, 1.0, 5f)
        assertTrue(
            "base change not applied immediately: ${fix.altitude}",
            fix.altitude in 498.0..502.0,
        )
    }

    @Test
    fun verticalAccuracy_isClamped() {
        val noise = AltitudeNoise(Random(42))
        assertEquals(3f, noise.next(350.0, 1.0, 0f).verticalAccuracy, 1e-6f)
        assertEquals(6f, noise.next(350.0, 1.0, 4f).verticalAccuracy, 1e-6f)
        assertEquals(15f, noise.next(350.0, 1.0, 100f).verticalAccuracy, 1e-6f)
    }
}
