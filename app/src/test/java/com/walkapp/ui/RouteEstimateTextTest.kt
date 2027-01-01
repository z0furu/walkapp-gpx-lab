package com.walkapp.ui

import com.walkapp.walk.TargetPace
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RouteEstimateTextTest {
    @Test fun returnUsesUnroundedDistanceAndSteps() {
        assertEquals(
            "單程 1.20 km · 約 1,695 步 · 21 分\n若走來回 2.40 km · 約 3,391 步 · 42 分",
            routeEstimateText(1200.0, 1.0, false),
        )
    }

    @Test fun closedLoopAndSliderLimits() {
        assertEquals(
            "一圈 1.00 km · 約 1,578 步 · 35 分\n若走兩圈 2.00 km · 約 3,155 步 · 70 分",
            routeEstimateText(1000.0, 0.5, true),
        )
        assertEquals(
            "一圈 1.00 km · 約 1,279 步 · 12 分\n若走兩圈 2.00 km · 約 2,559 步 · 23 分",
            routeEstimateText(1000.0, 1.5, true),
        )
    }

    @Test fun matchesUnclampedTargetPace() {
        val plan = requireNotNull(TargetPace.plan(3000, 35.0, 2000.0))
        val text = requireNotNull(routeEstimateText(plan.distance, plan.speed, false))
        assertTrue(text.lineSequence().first().endsWith("約 3,000 步 · 35 分"))
    }

    @Test fun shortRouteDoesNotShowZeroMinutes() {
        assertTrue(routeEstimateText(8.0, 1.0, false)!!.startsWith("單程 8 m · 約 11 步 · 不到 1 分"))
    }

    @Test fun invalidInputsHidePreview() {
        for (bad in listOf(0.0, -1.0, Double.NaN, Double.POSITIVE_INFINITY)) {
            assertNull(routeEstimateText(bad, 1.0, false))
            assertNull(routeEstimateText(1000.0, bad, false))
        }
    }
}
