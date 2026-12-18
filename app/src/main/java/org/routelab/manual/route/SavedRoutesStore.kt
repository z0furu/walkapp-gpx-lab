package org.routelab.manual.route

import org.routelab.manual.geo.LatLng
import org.routelab.manual.steps.KeyValueStorage
import org.routelab.manual.steps.readJson
import org.routelab.manual.steps.writeJson
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import java.util.Locale

data class SavedRoute(
    val id: Long,
    val name: String,
    val waypoints: List<LatLng>,
    val route: Route,
    val savedAtMillis: Long,
) {
    /** 只反轉這次載入的副本，保留路線點之間的完整軌跡。 */
    fun reversedForLoad(): SavedRoute = copy(
        name = "$name（反向）",
        waypoints = waypoints.reversed(),
        route = Route(route.points.reversed()),
    )
}

sealed interface SaveRouteResult {
    data class Saved(val route: SavedRoute) : SaveRouteResult
    data object Full : SaveRouteResult
}

/** 「我的路線」：可以存多條路線，之後一鍵載入，不必重新點選、規劃。 */
class SavedRoutesStore(
    private val storage: KeyValueStorage,
    private val nowMillis: () -> Long = System::currentTimeMillis,
) {
    private val _routes = MutableStateFlow(load())
    val routes: StateFlow<List<SavedRoute>> = _routes.asStateFlow()

    @Synchronized
    fun add(name: String, waypoints: List<LatLng>, routePoints: List<LatLng>): SaveRouteResult {
        require(routePoints.size >= 2) { "Route must contain at least 2 points" }
        val current = _routes.value
        if (current.size >= MAX) return SaveRouteResult.Full

        val route = Route(routePoints.toList())
        val trimmed = name.trim()
        val saved = SavedRoute(
            id = (current.maxOfOrNull { it.id } ?: 0L) + 1L,
            name = if (trimmed.isEmpty()) defaultName(route.totalLength) else trimmed.take(MAX_NAME),
            waypoints = waypoints.toList(),
            route = route,
            savedAtMillis = nowMillis(),
        )
        val updated = listOf(saved) + current
        persist(updated)
        _routes.value = updated
        return SaveRouteResult.Saved(saved)
    }

    @Synchronized
    fun remove(id: Long) {
        val current = _routes.value
        val updated = current.filterNot { it.id == id }
        if (updated.size == current.size) return
        persist(updated)
        _routes.value = updated
    }

    private fun load(): List<SavedRoute> {
        val dtos = storage.readJson<List<SavedRouteDto>>(KEY) ?: return emptyList()
        return dtos.filter { it.routePoints.size >= 2 }.map { dto ->
            SavedRoute(
                id = dto.id,
                name = dto.name,
                waypoints = dto.waypoints.map { LatLng(it.lat, it.lon) },
                route = Route(dto.routePoints.map { LatLng(it.lat, it.lon) }),
                savedAtMillis = dto.savedAtMillis,
            )
        }
    }

    private fun persist(list: List<SavedRoute>) {
        val dtos = list.map { r ->
            SavedRouteDto(
                id = r.id,
                name = r.name,
                waypoints = r.waypoints.map { LatLngDto(it.lat, it.lon) },
                routePoints = r.route.points.map { LatLngDto(it.lat, it.lon) },
                savedAtMillis = r.savedAtMillis,
            )
        }
        storage.writeJson(KEY, dtos)
    }

    @Serializable
    private data class LatLngDto(val lat: Double, val lon: Double)

    @Serializable
    private data class SavedRouteDto(
        val id: Long,
        val name: String,
        val waypoints: List<LatLngDto>,
        val routePoints: List<LatLngDto>,
        val savedAtMillis: Long,
    )

    companion object {
        const val KEY = "saved_routes"
        const val MAX = 20
        const val MAX_NAME = 30

        fun defaultName(meters: Double): String =
            String.format(Locale.US, "路線 %.2f km", meters / 1000.0)
    }
}
