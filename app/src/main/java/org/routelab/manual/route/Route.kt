package org.routelab.manual.route

import org.routelab.manual.geo.GeoMath
import org.routelab.manual.geo.LatLng

data class RoutePosition(val latLng: LatLng, val bearing: Double)

class Route(val points: List<LatLng>) {

    private data class Turn(val distance: Double, val angle: Double)

    private val cumDist: DoubleArray
    private val turns: List<Turn>
    val totalLength: Double

    init {
        require(points.isNotEmpty()) { "Route must contain at least 1 point" }

        cumDist = DoubleArray(points.size)
        val turnList = mutableListOf<Turn>()
        var prevBearing: Double? = null

        for (i in 0 until points.lastIndex) {
            val segLen = GeoMath.distance(points[i], points[i + 1])
            cumDist[i + 1] = cumDist[i] + segLen
            if (segLen > 0.0) {
                val brng = GeoMath.bearing(points[i], points[i + 1])
                if (prevBearing != null) {
                    turnList.add(Turn(cumDist[i], GeoMath.angleDiff(prevBearing, brng)))
                }
                prevBearing = brng
            }
        }

        turns = turnList
        totalLength = cumDist.last()
    }

    fun positionAt(distanceAlong: Double): RoutePosition {
        if (totalLength == 0.0) {
            return RoutePosition(points.first(), 0.0)
        }

        val d = distanceAlong.coerceIn(0.0, totalLength)
        if (d >= totalLength) {
            val seg = lowerBound(totalLength) - 1
            return RoutePosition(points.last(), GeoMath.bearing(points[seg], points[seg + 1]))
        }

        val seg = upperBound(d) - 1
        val bearing = GeoMath.bearing(points[seg], points[seg + 1])
        val offsetMeters = d - cumDist[seg]
        val latLng = if (offsetMeters == 0.0) {
            points[seg]
        } else {
            GeoMath.offset(points[seg], bearing, offsetMeters)
        }
        return RoutePosition(latLng, bearing)
    }

    fun maxTurnAhead(distanceAlong: Double, lookahead: Double): Double {
        if (lookahead <= 0.0 || turns.isEmpty()) return 0.0

        val start = distanceAlong.coerceIn(0.0, totalLength)
        val end = start + lookahead
        var maxAngle = 0.0

        for (turn in turns) {
            if (turn.distance > end) break
            if (turn.distance >= start && turn.angle > maxAngle) {
                maxAngle = turn.angle
            }
        }
        return maxAngle
    }

    fun pingPong(minLength: Double): Route {
        if (totalLength <= 0.0 || totalLength >= minLength) return this

        val extended = points.toMutableList()
        val forward = points.drop(1)
        val backward = points.reversed().drop(1)
        // Sum segment lengths in the same order Route's init does, so `length`
        // equals the resulting route's totalLength exactly.
        var length = totalLength
        var last = points.last()
        var reverse = true

        while (length < minLength) {
            for (p in if (reverse) backward else forward) {
                length += GeoMath.distance(last, p)
                extended.add(p)
                last = p
            }
            reverse = !reverse
        }
        return Route(extended)
    }

    private fun upperBound(target: Double): Int {
        var lo = 0
        var hi = cumDist.size
        while (lo < hi) {
            val mid = (lo + hi) ushr 1
            if (cumDist[mid] <= target) lo = mid + 1 else hi = mid
        }
        return lo
    }

    private fun lowerBound(target: Double): Int {
        var lo = 0
        var hi = cumDist.size
        while (lo < hi) {
            val mid = (lo + hi) ushr 1
            if (cumDist[mid] < target) lo = mid + 1 else hi = mid
        }
        return lo
    }
}
