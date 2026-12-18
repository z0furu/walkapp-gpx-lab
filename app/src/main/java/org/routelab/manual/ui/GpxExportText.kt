package org.routelab.manual.ui

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

object GpxExportText {
    const val BUTTON = "匯出 GPX"
    const val MIME = "application/gpx+xml"
    const val FAILED = "匯出 GPX 失敗"

    private val fileTime: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd-HHmm", Locale.US)

    fun fileName(timeMillis: Long, zone: ZoneId): String =
        "routelab-route-${fileTime.withZone(zone).format(Instant.ofEpochMilli(timeMillis))}.gpx"

    fun trackName(meters: Double): String = "WalkApp GPX Lab 路線 ${formatKm(meters)} km"

    fun exported(meters: Double): String = "已匯出 GPX（${formatKm(meters)} km）"
}
