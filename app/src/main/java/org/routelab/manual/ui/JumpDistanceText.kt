package org.routelab.manual.ui

import org.routelab.manual.geo.GeoMath
import org.routelab.manual.geo.LatLng
import java.util.Locale

object JumpDistanceText {
    fun format(meters: Double): String {
        val rounded = Math.round(meters).coerceAtLeast(0L)
        if (rounded < 1000L) return "$rounded m"
        val km = rounded / 1000.0
        return if (rounded < 99_950L) {
            String.format(Locale.US, "%.1f km", km)
        } else {
            "${Math.round(km)} km"
        }
    }

    fun between(from: LatLng?, to: LatLng): Double? =
        from?.let { GeoMath.distance(it, to) }

    fun fromCurrent(from: LatLng?, to: LatLng): String? =
        between(from, to)?.let { "距目前 ${format(it)}" }

    fun jumped(meters: Double?, label: String?): String? = when {
        label != null && meters != null -> "${FavoriteText.shortcutJumped(label)}（${format(meters)}）"
        label != null -> FavoriteText.shortcutJumped(label)
        meters != null -> "已瞬移 ${format(meters)}"
        else -> null
    }
}
