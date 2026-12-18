package org.routelab.manual.walk

import kotlin.random.Random

data class AltitudeFix(
    val altitude: Double,
    val verticalAccuracy: Float,
)

class AltitudeNoise(random: Random) {
    private val noise = SmoothNoise(
        min = -MAX_DRIFT_METERS,
        max = MAX_DRIFT_METERS,
        maxStepPerSec = MAX_STEP_PER_SEC,
        random = random,
    )

    fun next(base: Double, dtSec: Double, horizontalAccuracy: Float): AltitudeFix {
        val dt = dtSec.coerceIn(0.0, MAX_DT_SEC)
        val altitude = base + noise.next(dt)
        val verticalAccuracy = (horizontalAccuracy * VERTICAL_ACCURACY_SCALE)
            .coerceIn(MIN_VERTICAL_ACCURACY, MAX_VERTICAL_ACCURACY)
        return AltitudeFix(
            altitude = altitude,
            verticalAccuracy = verticalAccuracy,
        )
    }

    companion object {
        const val MAX_DRIFT_METERS = 2.0
        const val MAX_STEP_PER_SEC = 0.15
        const val MAX_DT_SEC = 5.0

        private const val VERTICAL_ACCURACY_SCALE = 1.5f
        private const val MIN_VERTICAL_ACCURACY = 3f
        private const val MAX_VERTICAL_ACCURACY = 15f
    }
}
