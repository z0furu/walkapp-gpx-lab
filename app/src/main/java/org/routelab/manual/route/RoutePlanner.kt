package org.routelab.manual.route

import org.routelab.manual.geo.GeoMath
import org.routelab.manual.geo.LatLng
import kotlin.coroutines.cancellation.CancellationException

data class PlannedRoute(val route: Route, val isFallback: Boolean)

class RoutePlanner(private val client: OsrmClient) {
    suspend fun plan(waypoints: List<LatLng>): PlannedRoute =
        try {
            PlannedRoute(Route(startFromWaypoint(waypoints.first(), client.footRoute(waypoints))), isFallback = false)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            PlannedRoute(Route(waypoints), isFallback = true)
        }

    /**
     * OSRM 會把起點吸附到最近道路。起點在路外（例如跳轉點、真實位置）時，
     * 補一段起點 → 吸附點的直線，讓走路從原起點出發，不會瞬移。
     */
    private fun startFromWaypoint(start: LatLng, points: List<LatLng>): List<LatLng> =
        if (points.isNotEmpty() && GeoMath.distance(start, points.first()) > SNAP_TOLERANCE_M) {
            listOf(start) + points
        } else {
            points
        }

    private companion object {
        const val SNAP_TOLERANCE_M = 1.0
    }
}
