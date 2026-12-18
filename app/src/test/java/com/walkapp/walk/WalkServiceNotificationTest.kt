package com.walkapp.walk

import com.walkapp.geo.LatLng
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WalkServiceNotificationTest {

    @Test
    fun manualMode_showsRemainingMeters() {
        val state = WalkState(
            status = WalkStatus.WALKING,
            remaining = 123.7,
            targetSteps = null,
        )
        assertEquals("行走中 · 剩 123 m", notificationText(state, "行走中"))
    }

    @Test
    fun targetMode_showsStepsProgress() {
        val state = WalkState(
            status = WalkStatus.WALKING,
            remaining = 690.0,
            steps = 120L,
            targetSteps = 500L,
        )
        assertEquals("行走中 · 這趟 120 / 500 步", notificationText(state, "行走中"))
    }

    @Test
    fun targetModeArrived_showsStepsProgress() {
        val state = WalkState(
            status = WalkStatus.ARRIVED,
            remaining = 0.0,
            steps = 500L,
            targetSteps = 500L,
        )
        assertEquals("已到達 · 這趟 500 / 500 步", notificationText(state, "已到達"))
    }

    @Test
    fun holding_showsAnchor() {
        val state = WalkState(
            status = WalkStatus.HOLDING,
            anchor = LatLng(25.033, 121.5654),
        )
        assertEquals("維持位置 · 25.03300, 121.56540", notificationText(state, "維持位置"))
    }

    @Test
    fun autoWalking_hasPrefix() {
        val state = WalkState(
            status = WalkStatus.WALKING,
            remaining = 690.0,
            steps = 120L,
            targetSteps = 500L,
        )
        val text = notificationText(state, "行走中", auto = true)
        assertTrue("Expected auto prefix, got: $text", text.startsWith("自動 · 行走中 · 這趟 "))
        assertEquals("自動 · 行走中 · 這趟 120 / 500 步", text)
    }

    @Test
    fun autoPaused_hasPrefix() {
        val state = WalkState(
            status = WalkStatus.PAUSED,
            remaining = 690.0,
            steps = 120L,
            targetSteps = 500L,
        )
        assertEquals("自動 · 已暫停 · 這趟 120 / 500 步", notificationText(state, "已暫停", auto = true))
    }

    @Test
    fun autoHolding_noPrefix() {
        val state = WalkState(
            status = WalkStatus.HOLDING,
            anchor = LatLng(25.033, 121.5654),
        )
        assertEquals(
            notificationText(state, "維持位置", auto = false),
            notificationText(state, "維持位置", auto = true),
        )
    }
}
