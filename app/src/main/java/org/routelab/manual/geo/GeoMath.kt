package org.routelab.manual.geo

import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import java.util.Locale
import kotlin.math.sqrt

data class LatLng(val lat: Double, val lon: Double)

/** 「緯度, 經度」，小數 5 位。 */
fun LatLng.coordsText(): String = String.format(Locale.US, "%.5f, %.5f", lat, lon)

object GeoMath {
    private const val EARTH_RADIUS_M = 6_371_000.0

    fun distance(a: LatLng, b: LatLng): Double {
        val dLat = Math.toRadians(b.lat - a.lat)
        val dLon = Math.toRadians(b.lon - a.lon)
        val lat1 = Math.toRadians(a.lat)
        val lat2 = Math.toRadians(b.lat)

        val sinHalfLat = sin(dLat / 2.0)
        val sinHalfLon = sin(dLon / 2.0)
        val h = sinHalfLat * sinHalfLat + cos(lat1) * cos(lat2) * sinHalfLon * sinHalfLon
        return 2.0 * EARTH_RADIUS_M * atan2(sqrt(h), sqrt((1.0 - h).coerceAtLeast(0.0)))
    }

    fun bearing(a: LatLng, b: LatLng): Double {
        val lat1 = Math.toRadians(a.lat)
        val lat2 = Math.toRadians(b.lat)
        val dLon = Math.toRadians(b.lon - a.lon)

        val y = sin(dLon) * cos(lat2)
        val x = cos(lat1) * sin(lat2) - sin(lat1) * cos(lat2) * cos(dLon)
        return ((Math.toDegrees(atan2(y, x)) % 360.0) + 360.0) % 360.0
    }

    fun offset(p: LatLng, bearingDeg: Double, meters: Double): LatLng {
        val angularDist = meters / EARTH_RADIUS_M
        val lat1 = Math.toRadians(p.lat)
        val lon1 = Math.toRadians(p.lon)
        val brng = Math.toRadians(bearingDeg)

        val sinLat2 = sin(lat1) * cos(angularDist) + cos(lat1) * sin(angularDist) * cos(brng)
        val lat2 = asin(sinLat2.coerceIn(-1.0, 1.0))
        val lon2 = lon1 + atan2(
            sin(brng) * sin(angularDist) * cos(lat1),
            cos(angularDist) - sin(lat1) * sin(lat2),
        )
        return LatLng(Math.toDegrees(lat2), Math.toDegrees(lon2))
    }

    fun angleDiff(a: Double, b: Double): Double {
        val raw = abs((a - b) % 360.0)
        return if (raw > 180.0) 360.0 - raw else raw
    }
}
