package org.routelab.manual.route

import org.routelab.manual.geo.LatLng
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

/** 把路線點寫成 GPX 1.1（單一 trk／trkseg）。 */
object GpxWriter {

    private val timeFormat: DateTimeFormatter =
        DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).withZone(ZoneOffset.UTC)

    fun write(points: List<LatLng>, name: String, timeMillis: Long): String {
        require(points.isNotEmpty()) { "GPX needs at least 1 point" }
        val safeName = escape(name)
        val time = timeFormat.format(Instant.ofEpochMilli(timeMillis))
        return buildString {
            append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
            append("<gpx version=\"1.1\" creator=\"WalkApp GPX Lab\" xmlns=\"http://www.topografix.com/GPX/1/1\">\n")
            append("  <metadata>\n")
            append("    <name>").append(safeName).append("</name>\n")
            append("    <time>").append(time).append("</time>\n")
            append("  </metadata>\n")
            append("  <trk>\n")
            append("    <name>").append(safeName).append("</name>\n")
            append("    <trkseg>\n")
            for (p in points) {
                append(String.format(Locale.US, "      <trkpt lat=\"%.7f\" lon=\"%.7f\"/>\n", p.lat, p.lon))
            }
            append("    </trkseg>\n")
            append("  </trk>\n")
            append("</gpx>\n")
        }
    }

    fun escape(text: String): String = buildString(text.length) {
        for (c in text) {
            when (c) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&apos;")
                else -> append(c)
            }
        }
    }
}
