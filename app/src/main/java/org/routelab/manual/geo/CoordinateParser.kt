package org.routelab.manual.geo

object CoordinateParser {
    private val SEPARATOR = Regex("[\\s,，]+")

    fun parse(text: String): LatLng? {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return null

        val unwrapped = if (trimmed.startsWith('(') && trimmed.endsWith(')') && trimmed.length >= 2) {
            trimmed.substring(1, trimmed.length - 1).trim()
        } else {
            trimmed
        }
        if (unwrapped.isEmpty()) return null

        val parts = unwrapped.split(SEPARATOR)
        if (parts.size != 2) return null

        val lat = parts[0].toDoubleOrNull() ?: return null
        val lon = parts[1].toDoubleOrNull() ?: return null
        if (!lat.isFinite() || !lon.isFinite()) return null
        if (lat !in -90.0..90.0 || lon !in -180.0..180.0) return null

        return LatLng(lat, lon)
    }
}
