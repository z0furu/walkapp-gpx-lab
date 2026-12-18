package org.routelab.manual.route

import org.routelab.manual.geo.GeoMath
import org.routelab.manual.geo.LatLng
import kotlin.random.Random

/** 隨機繞圈：以中心點為起訖，產生 3 個中途點，相鄰間隔約 120°，形成一圈。 */
object RandomLoop {
    const val MIN_RADIUS_M = 100
    const val MAX_RADIUS_M = 3000
    val RADIUS_OPTIONS = listOf(300, 500, 1000)
    const val DEFAULT_RADIUS_M = 500

    fun waypoints(center: LatLng, radiusM: Int, random: Random): List<LatLng> {
        val r = radiusM.coerceIn(MIN_RADIUS_M, MAX_RADIUS_M)
        val dir = if (random.nextBoolean()) 1 else -1
        var bearing = random.nextDouble(0.0, 360.0)
        val mids = (0 until 3).map { k ->
            if (k > 0) bearing += dir * (120 + random.nextInt(-20, 21))
            bearing = ((bearing % 360.0) + 360.0) % 360.0
            val dist = r * (0.6 + 0.4 * random.nextDouble())
            GeoMath.offset(center, bearing, dist)
        }
        return listOf(center) + mids + center
    }
}
