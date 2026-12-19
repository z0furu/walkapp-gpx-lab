package com.walkapp.walk

import com.walkapp.geo.GeoMath
import com.walkapp.geo.LatLng
import kotlin.random.Random

class HoldSimulator(
    private val anchor: LatLng,
    random: Random,
    private val fixed: Boolean = false,
) {
    private val eastNoise = SmoothNoise(-1.0, 1.0, 0.2, random)
    private val northNoise = SmoothNoise(-1.0, 1.0, 0.2, random)
    private val accuracyNoise = SmoothNoise(3.0, 8.0, 0.5, random)
    private val bearingNoise = SmoothNoise(0.0, 360.0, 5.0, random)

    fun step(dtSec: Double): WalkSample {
        val dt = if (dtSec.isFinite() && dtSec > 0.0) dtSec else 0.0
        val east = eastNoise.next(dt)
        val north = northNoise.next(dt)
        val accuracy = accuracyNoise.next(dt).toFloat()
        val bearing = bearingNoise.next(dt)

        val latLng = if (fixed) anchor else {
            val shiftedEast = GeoMath.offset(anchor, 90.0, east)
            GeoMath.offset(shiftedEast, 0.0, north)
        }

        return WalkSample(
            latLng = latLng,
            bearing = bearing,
            speed = 0.0,
            accuracy = accuracy,
            distanceAlong = 0.0,
            remaining = 0.0,
            arrived = false,
        )
    }
}
