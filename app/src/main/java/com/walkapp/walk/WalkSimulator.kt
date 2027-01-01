package com.walkapp.walk

import com.walkapp.geo.GeoMath
import com.walkapp.geo.LatLng
import com.walkapp.route.Route
import kotlin.random.Random

data class WalkSample(
    val latLng: LatLng,
    val bearing: Double,
    val speed: Double,
    val accuracy: Float,
    val distanceAlong: Double,
    val remaining: Double,
    val arrived: Boolean,
)

class WalkSimulator(private val route: Route, private val random: Random) {

    val destination: LatLng get() = route.points.last()

    private val speedNoise = SmoothNoise(0.85, 1.15, 0.03, random)
    private val driftNoise = SmoothNoise(-1.5, 1.5, 0.3, random)
    private val accuracyNoise = SmoothNoise(3.0, 8.0, 0.5, random)

    private var distanceAlong = 0.0
    private var turnMultiplier = 1.0
    private var driftScale = 1.0
    private var lastOutput: LatLng? = null

    fun step(dtSec: Double, baseSpeed: Double, moving: Boolean): WalkSample {
        val dt = if (dtSec.isFinite() && dtSec > 0.0) dtSec else 0.0
        val base = if (baseSpeed.isFinite() && baseSpeed > 0.0) baseSpeed else 0.0
        val total = route.totalLength

        val canMove = moving && distanceAlong < total

        val speedFactor = speedNoise.next(dt)
        val drift = driftNoise.next(dt)
        val accuracy = accuracyNoise.next(dt).toFloat()

        // Slow down smoothly before sharp corners.
        val sharpAhead = route.maxTurnAhead(distanceAlong, 8.0) > 30.0
        turnMultiplier = approach(turnMultiplier, if (sharpAhead) 0.7 else 1.0, 0.1 * dt)
        // Fade lateral drift around corners so the route normal's rotation does not swing the point.
        driftScale = approach(driftScale, if (sharpAhead) 0.3 else 1.0, 0.25 * dt)

        val speed = if (canMove) base * speedFactor * turnMultiplier else 0.0
        if (canMove) {
            distanceAlong = (distanceAlong + speed * dt).coerceIn(0.0, total)
        }

        val pos = route.positionAt(distanceAlong)
        val lateral = drift * driftScale
        val target = if (lateral == 0.0) {
            pos.latLng
        } else {
            GeoMath.offset(pos.latLng, (pos.bearing + 90.0) % 360.0, lateral)
        }

        val maxDisp = if (canMove) (base * 1.15 + 0.3) * dt else 0.4 * dt
        val prev = lastOutput
        val output = if (prev == null || GeoMath.distance(prev, target) <= maxDisp) {
            target
        } else {
            GeoMath.offset(prev, GeoMath.bearing(prev, target), maxDisp)
        }
        lastOutput = output

        val bearing = ((pos.bearing + (random.nextDouble() * 2.0 - 1.0) * 3.0) % 360.0 + 360.0) % 360.0

        return WalkSample(
            latLng = output,
            bearing = bearing,
            speed = speed,
            accuracy = accuracy,
            distanceAlong = distanceAlong,
            remaining = maxOf(0.0, total - distanceAlong),
            arrived = distanceAlong >= total,
        )
    }

    private fun approach(current: Double, target: Double, maxDelta: Double): Double =
        current + (target - current).coerceIn(-maxDelta, maxDelta)
}
