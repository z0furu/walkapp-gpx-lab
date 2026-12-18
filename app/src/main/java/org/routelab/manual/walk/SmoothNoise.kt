package org.routelab.manual.walk

import kotlin.random.Random

/**
 * Bounded, slowly-varying noise. Each call moves at most [maxStepPerSec] * dt away from the
 * previous value, never leaves [min, max], and is gently pulled back toward the midpoint.
 */
class SmoothNoise(
    val min: Double,
    val max: Double,
    val maxStepPerSec: Double,
    private val random: Random,
) {
    private val center = (min + max) / 2.0
    private var value = center

    fun next(dtSec: Double): Double {
        val limit = maxStepPerSec * dtSec
        val pull = (center - value) * 0.1 * dtSec
        val jitter = (random.nextDouble() * 2.0 - 1.0) * limit
        value = (value + (pull + jitter).coerceIn(-limit, limit)).coerceIn(min, max)
        return value
    }
}
