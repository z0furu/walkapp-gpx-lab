package org.routelab.manual.ui

import org.routelab.manual.geo.Favorite
import org.routelab.manual.geo.GeoMath
import org.routelab.manual.geo.JumpHistoryEntry
import org.routelab.manual.geo.JumpHistoryStore
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

object JumpHistoryText {
    private val timeFormatter: DateTimeFormatter =
        DateTimeFormatter.ofPattern("MM/dd HH:mm", Locale.US)

    fun time(atMillis: Long, zone: ZoneId): String =
        timeFormatter.format(Instant.ofEpochMilli(atMillis).atZone(zone))

    fun favoriteName(entry: JumpHistoryEntry, favorites: List<Favorite>): String? =
        favorites
            .asSequence()
            .map { favorite -> favorite to GeoMath.distance(entry.point, favorite.point) }
            .filter { (_, distance) -> distance < JumpHistoryStore.DUPLICATE_METERS }
            .minByOrNull { (_, distance) -> distance }
            ?.first
            ?.name

    fun label(entry: JumpHistoryEntry, favorites: List<Favorite>): String =
        favoriteName(entry, favorites) ?: FavoriteText.coords(entry.point)

    fun empty(): String = "還沒有瞬移紀錄。跳轉過的位置會自動出現在這裡。"

    fun confirmClear(): String = "清除全部瞬移歷史？"
}
