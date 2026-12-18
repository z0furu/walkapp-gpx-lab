package org.routelab.manual.ui

import org.routelab.manual.geo.AltitudeSettingsStore
import java.util.Locale

object AltitudeText {
    private val NUMBER_PATTERN = Regex("""^-?\d+(\.\d+)?$""")

    fun parse(input: String): Double? {
        val trimmed = input.trim()
        if (!NUMBER_PATTERN.matches(trimmed)) return null
        val value = trimmed.toDouble()
        if (!value.isFinite()) return null
        return value.takeIf { it in AltitudeSettingsStore.MIN_METERS..AltitudeSettingsStore.MAX_METERS }
    }

    fun format(meters: Double): String {
        val formatted = String.format(Locale.US, "%.1f", meters).removeSuffix(".0")
        return if (formatted == "-0") "0" else formatted
    }

    fun title(): String = "模擬海拔"

    fun hint(): String = "模擬位置的基準海拔（公尺），實際送出時會加上 ±2 m 的自然起伏。"

    fun error(): String = "請輸入 -100～9000 之間的數字"
}
