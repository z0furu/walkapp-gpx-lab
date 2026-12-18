package org.routelab.manual.geo

import org.routelab.manual.steps.KeyValueStorage
import org.routelab.manual.steps.readJson
import org.routelab.manual.steps.writeJson
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable

data class Favorite(
    val id: Long,
    val name: String,
    val point: LatLng,
    val createdAtMillis: Long,
)

sealed interface AddResult {
    data class Added(val favorite: Favorite) : AddResult
    data object Full : AddResult
    data object Duplicate : AddResult
}

class FavoritesStore(
    private val storage: KeyValueStorage,
    private val nowMillis: () -> Long = System::currentTimeMillis,
) {
    private val _favorites = MutableStateFlow(load())
    val favorites: StateFlow<List<Favorite>> = _favorites.asStateFlow()

    @Synchronized
    fun add(name: String, point: LatLng): AddResult {
        val current = _favorites.value
        if (current.any { GeoMath.distance(it.point, point) < DUPLICATE_METERS }) {
            return AddResult.Duplicate
        }
        if (current.size >= MAX) {
            return AddResult.Full
        }

        val trimmed = name.trim()
        val resolvedName = if (trimmed.isEmpty()) point.coordsText() else trimmed.take(MAX_NAME)
        val nextId = (current.maxOfOrNull { it.id } ?: 0L) + 1L
        val favorite = Favorite(
            id = nextId,
            name = resolvedName,
            point = point,
            createdAtMillis = nowMillis(),
        )

        val updated = listOf(favorite) + current
        persist(updated)
        _favorites.value = updated
        return AddResult.Added(favorite)
    }

    @Synchronized
    fun remove(id: Long) {
        val current = _favorites.value
        val updated = current.filterNot { it.id == id }
        if (updated.size == current.size) return

        persist(updated)
        _favorites.value = updated
    }

    private fun load(): List<Favorite> {
        val dtos = storage.readJson<List<FavoriteDto>>(KEY) ?: return emptyList()
        return dtos.map { dto ->
            Favorite(
                id = dto.id,
                name = dto.name,
                point = LatLng(dto.lat, dto.lon),
                createdAtMillis = dto.createdAt,
            )
        }
    }

    private fun persist(list: List<Favorite>) {
        val dtos = list.map { fav ->
            FavoriteDto(
                id = fav.id,
                name = fav.name,
                lat = fav.point.lat,
                lon = fav.point.lon,
                createdAt = fav.createdAtMillis,
            )
        }
        storage.writeJson(KEY, dtos)
    }

    @Serializable
    private data class FavoriteDto(
        val id: Long,
        val name: String,
        val lat: Double,
        val lon: Double,
        val createdAt: Long,
    )

    companion object {
        const val KEY = "favorites"
        const val MAX = 50
        const val MAX_NAME = 30
        const val DUPLICATE_METERS = 5.0
    }
}
