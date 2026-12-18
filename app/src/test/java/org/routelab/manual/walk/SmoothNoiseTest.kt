package org.routelab.manual.walk

import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class SmoothNoiseTest {

    @Test
    fun staysInBoundsAndStepLimited() {
        val noise = SmoothNoise(-1.5, 1.5, 0.3, Random(42))
        var prev = 0.0
        repeat(10_000) {
            val v = noise.next(1.0)
            assertTrue("out of range: $v", v >= -1.5 && v <= 1.5)
            if (it > 0) assertTrue("step too large", Math.abs(v - prev) <= 0.3 + 1e-9)
            prev = v
        }
    }
}
