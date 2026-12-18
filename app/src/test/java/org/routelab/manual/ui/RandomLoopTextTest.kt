package org.routelab.manual.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class RandomLoopTextTest {
    @Test
    fun radiusLabels() {
        assertEquals("500 m", RandomLoopText.radiusLabel(500))
        assertEquals("1 km", RandomLoopText.radiusLabel(1000))
        assertEquals("1.5 km", RandomLoopText.radiusLabel(1500))
    }

    @Test
    fun generatedMessage() {
        assertEquals("已產生隨機繞圈路線（半徑 500 m），再按一次可換一條", RandomLoopText.generated(500))
        assertEquals("已產生隨機繞圈路線（半徑 1 km），再按一次可換一條", RandomLoopText.generated(1000))
    }
}
