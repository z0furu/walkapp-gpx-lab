package com.walkapp.ui

import com.walkapp.walk.TargetPace
import java.util.Locale
import kotlin.math.roundToLong

/** 與目標配速共用平均步幅與速度效率，實際行走仍受轉彎與隨機步幅影響。 */
internal fun routeEstimateText(meters: Double, speed: Double, closed: Boolean): String? {
    if (!meters.isFinite() || meters <= 0.0 || speed !in TargetPace.MIN_SPEED..TargetPace.MAX_SPEED) return null
    val effectiveSpeed = speed * TargetPace.EFFICIENCY
    val stride = TargetPace.strideAt(TargetPace.MEAN_STRIDE, effectiveSpeed)

    fun row(label: String, distance: Double): String {
        val steps = (distance / stride).roundToLong()
        val count = if (steps == 0L) "不到 1" else String.format(Locale.US, "約 %,d", steps)
        val minutes = distance / effectiveSpeed / 60
        val time = if (minutes < 1) "不到 1 分" else "${minutes.roundToLong()} 分"
        val length = when {
            distance < 1 -> "不到 1 m"
            distance < 10 -> "${distance.roundToLong()} m"
            else -> "${formatKm(distance)} km"
        }
        return "$label $length · $count 步 · $time"
    }

    val once = row(if (closed) "一圈" else "單程", meters)
    val twice = row(if (closed) "若走兩圈" else "若走來回", meters * 2)
    return "$once\n$twice"
}
