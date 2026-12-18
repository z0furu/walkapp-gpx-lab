package org.routelab.manual.geo

import java.net.URLDecoder

data class SharedLocation(
    val point: LatLng,
    val label: String?,
)

object SharedLocationParser {
    private val GEO_QUERY_REGEX =
        Regex("""^\s*(-?\d+(?:\.\d+)?)\s*,\s*(-?\d+(?:\.\d+)?)\s*(?:\((.*)\))?\s*$""")
    private val GEO_IN_TEXT_REGEX = Regex("""geo:\S+""", RegexOption.IGNORE_CASE)
    private val AT_COORDS_REGEX = Regex("""@(-?\d+\.\d+),(-?\d+\.\d+)""")
    private val QUERY_PARAM_REGEX =
        Regex("""(?:[?&])(?:q|query|ll|destination)=([^&\s]+)""", RegexOption.IGNORE_CASE)
    private val SENTENCE_COORDS_REGEX =
        Regex("""(?<![\d.])(-?\d{1,2}\.\d+)\s*[,，]\s*(-?\d{1,3}\.\d+)(?![\d.])""")

    fun fromGeoUri(uri: String): SharedLocation? {
        val trimmed = uri.trim()
        if (!trimmed.startsWith("geo:", ignoreCase = true)) return null

        val rest = trimmed.substring(4)
        val qIndex = rest.indexOf('?')
        val pathWithParams = if (qIndex >= 0) rest.substring(0, qIndex) else rest
        val query = if (qIndex >= 0) rest.substring(qIndex + 1) else null

        if (query != null) {
            val qRaw = query.split('&')
                .firstOrNull { it.startsWith("q=") }
                ?.substring(2)
            if (qRaw != null) {
                val decoded = decodeUrl(qRaw)
                val match = GEO_QUERY_REGEX.matchEntire(decoded)
                if (match != null) {
                    val point = validLatLng(
                        match.groupValues[1].toDoubleOrNull(),
                        match.groupValues[2].toDoubleOrNull(),
                    )
                    if (point != null) {
                        val label = match.groupValues[3].trim().ifEmpty { null }
                        return SharedLocation(point, label)
                    }
                }
            }
        }

        val pathPart = pathWithParams.substringBefore(';')
        val parts = pathPart.split(',')
        if (parts.size != 2) return null
        val point = validLatLng(
            parts[0].trim().toDoubleOrNull(),
            parts[1].trim().toDoubleOrNull(),
        ) ?: return null
        if (point.lat == 0.0 && point.lon == 0.0) return null

        return SharedLocation(point, null)
    }

    fun fromText(text: String, subject: String? = null): SharedLocation? {
        val subjectLabel = subject?.trim()?.ifEmpty { null }

        GEO_IN_TEXT_REGEX.find(text)?.let { match ->
            fromGeoUri(match.value)?.let { geoLoc ->
                return SharedLocation(geoLoc.point, geoLoc.label ?: subjectLabel)
            }
        }

        for (match in AT_COORDS_REGEX.findAll(text)) {
            val point = validLatLng(
                match.groupValues[1].toDoubleOrNull(),
                match.groupValues[2].toDoubleOrNull(),
            )
            if (point != null) return SharedLocation(point, subjectLabel)
        }

        for (match in QUERY_PARAM_REGEX.findAll(text)) {
            val decoded = decodeUrl(match.groupValues[1])
            val point = CoordinateParser.parse(decoded)
            if (point != null) return SharedLocation(point, subjectLabel)
        }

        CoordinateParser.parse(text)?.let { point ->
            return SharedLocation(point, subjectLabel)
        }

        for (match in SENTENCE_COORDS_REGEX.findAll(text)) {
            val point = validLatLng(
                match.groupValues[1].toDoubleOrNull(),
                match.groupValues[2].toDoubleOrNull(),
            )
            if (point != null) return SharedLocation(point, subjectLabel)
        }

        return null
    }

    private fun decodeUrl(raw: String): String =
        runCatching { URLDecoder.decode(raw, "UTF-8") }.getOrDefault(raw)

    private fun validLatLng(lat: Double?, lon: Double?): LatLng? {
        if (lat == null || lon == null) return null
        if (!lat.isFinite() || !lon.isFinite()) return null
        if (lat !in -90.0..90.0 || lon !in -180.0..180.0) return null
        return LatLng(lat, lon)
    }
}
