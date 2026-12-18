package com.walkapp.auto

import com.walkapp.geo.LatLng
import com.walkapp.route.Route
import com.walkapp.steps.KeyValueStorage
import com.walkapp.steps.readJson
import com.walkapp.steps.writeJson
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable

data class DailyRoute(
    val waypoints: List<LatLng>,
    val route: Route,
    val savedAtMillis: Long,
)

class DailyRouteStore(
    private val storage: KeyValueStorage,
    private val nowMillis: () -> Long = System::currentTimeMillis,
) {
    private val _saved = MutableStateFlow(load())
    val saved: StateFlow<DailyRoute?> = _saved.asStateFlow()

    @Synchronized
    fun save(waypoints: List<LatLng>, routePoints: List<LatLng>): DailyRoute {
        require(routePoints.size >= 2) { "Route must contain at least 2 points" }

        val savedAt = nowMillis()
        val dto = DailyRouteDto(
            waypoints = waypoints.map { LatLngDto(it.lat, it.lon) },
            routePoints = routePoints.map { LatLngDto(it.lat, it.lon) },
            savedAtMillis = savedAt,
        )
        storage.writeJson(KEY_ROUTE, dto)

        val dailyRoute = DailyRoute(
            waypoints = waypoints.toList(),
            route = Route(routePoints.toList()),
            savedAtMillis = savedAt,
        )
        _saved.value = dailyRoute
        return dailyRoute
    }

    @Synchronized
    fun load(): DailyRoute? {
        val dto = storage.readJson<DailyRouteDto>(KEY_ROUTE) ?: return null
        if (dto.routePoints.size < 2) return null

        return DailyRoute(
            waypoints = dto.waypoints.map { LatLng(it.lat, it.lon) },
            route = Route(dto.routePoints.map { LatLng(it.lat, it.lon) }),
            savedAtMillis = dto.savedAtMillis,
        )
    }

    @Synchronized
    fun clear() {
        storage.putString(KEY_ROUTE, "")
        _saved.value = null
    }

    @Serializable
    private data class LatLngDto(
        val lat: Double,
        val lon: Double,
    )

    @Serializable
    private data class DailyRouteDto(
        val waypoints: List<LatLngDto>,
        val routePoints: List<LatLngDto>,
        val savedAtMillis: Long,
    )

    companion object {
        const val KEY_ROUTE = "daily_route"
    }
}
