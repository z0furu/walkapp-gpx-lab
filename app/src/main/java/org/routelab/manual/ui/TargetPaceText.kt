package org.routelab.manual.ui

import org.routelab.manual.walk.PaceClamp
import org.routelab.manual.walk.PacePlan
import java.util.Locale
import kotlin.math.roundToInt

object TargetPaceText {
    fun parseSteps(input: String): Long? =
        input.trim().toLongOrNull()?.takeIf { it in 100L..30000L }

    fun parseMinutes(input: String): Int? =
        input.trim().toIntOrNull()?.takeIf { it in 1..600 }

    fun preview(plan: PacePlan): String {
        val speed = String.format(Locale.US, "%.2f", plan.speed)
        val minutes = plan.estimatedMinutes.roundToInt()
        val km = formatKm(plan.distance)
        val base = "速度 $speed m/s · 預估 $minutes 分 · 需走 $km km"
        return if (plan.laps > 1.0) {
            val laps = String.format(Locale.US, "%.1f", plan.laps)
            "$base（來回約 $laps 趟）"
        } else {
            base
        }
    }

    fun warning(plan: PacePlan): String? {
        val minutes = plan.estimatedMinutes.roundToInt()
        return when (plan.clamp) {
            PaceClamp.TOO_FAST -> "時間太短，最快約需 $minutes 分"
            PaceClamp.TOO_SLOW -> "時間較長，約 $minutes 分就會走完"
            PaceClamp.NONE -> null
        }
    }

    fun walking(steps: Long, target: Long, speed: Double): String {
        val formattedSpeed = String.format(Locale.US, "%.2f", speed)
        return "這趟 $steps / $target 步 · 速度 $formattedSpeed m/s"
    }
}
