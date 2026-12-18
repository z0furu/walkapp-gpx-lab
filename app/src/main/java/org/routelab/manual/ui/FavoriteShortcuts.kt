package org.routelab.manual.ui

import org.routelab.manual.geo.Favorite
import org.routelab.manual.geo.LatLng

data class ShortcutSpec(
    val id: String,
    val shortLabel: String,
    val longLabel: String,
    val point: LatLng,
    val name: String,
)

data class ShortcutJump(
    val point: LatLng,
    val name: String,
)

object FavoriteShortcuts {
    const val ACTION = "org.routelab.manual.action.JUMP_FAVORITE"
    const val EXTRA_LAT = "lat"
    const val EXTRA_LON = "lon"
    const val EXTRA_NAME = "name"
    const val MAX = 4
    const val SHORT_LABEL_MAX = 10
    const val LONG_LABEL_MAX = 25
    const val ID_PREFIX = "fav-"

    fun idFor(favorite: Favorite): String = "$ID_PREFIX${favorite.id}-${favorite.createdAtMillis}"

    fun specs(favorites: List<Favorite>, maxCount: Int): List<ShortcutSpec> {
        val limit = minOf(MAX, maxCount).coerceAtLeast(0)
        if (limit == 0 || favorites.isEmpty()) return emptyList()
        return favorites.take(limit).map { fav ->
            val resolvedName = fav.name.trim().ifEmpty { FavoriteText.coords(fav.point) }
            ShortcutSpec(
                id = idFor(fav),
                shortLabel = ellipsize(resolvedName, SHORT_LABEL_MAX),
                longLabel = ellipsize(resolvedName, LONG_LABEL_MAX),
                point = fav.point,
                name = resolvedName,
            )
        }
    }

    fun toDisable(pinnedIds: Collection<String>, favorites: List<Favorite>): List<String> {
        val activeIds = favorites.mapTo(HashSet()) { idFor(it) }
        return pinnedIds.filter { it.startsWith(ID_PREFIX) && it !in activeIds }
    }

    fun parse(action: String?, lat: Double?, lon: Double?, name: String?): ShortcutJump? {
        if (action != ACTION) return null
        if (lat == null || lon == null) return null
        if (!lat.isFinite() || !lon.isFinite()) return null
        if (lat !in -90.0..90.0 || lon !in -180.0..180.0) return null
        val point = LatLng(lat, lon)
        val resolvedName = name?.trim()?.ifEmpty { null } ?: FavoriteText.coords(point)
        return ShortcutJump(point = point, name = resolvedName)
    }

    private fun ellipsize(s: String, max: Int): String {
        if (s.codePointCount(0, s.length) <= max) return s
        val endIndex = s.offsetByCodePoints(0, max - 1)
        return s.substring(0, endIndex) + "…"
    }
}
