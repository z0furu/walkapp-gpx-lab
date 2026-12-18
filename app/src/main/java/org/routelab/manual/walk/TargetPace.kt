package org.routelab.manual.walk

enum class PaceClamp { NONE, TOO_FAST, TOO_SLOW }

data class PacePlan(
    val speed: Double,
    val rawSpeed: Double,
    val clamp: PaceClamp,
    val estimatedMinutes: Double,
    val distance: Double,
    val laps: Double,
)

object TargetPace {
    const val MIN_SPEED = 0.5
    const val MAX_SPEED = 1.5
    const val MEAN_STRIDE = 0.70
    const val EFFICIENCY = 0.95
    const val ADJUST_PERIOD_SEC = 60.0
    const val MAX_ADJUST = 0.05

    fun strideAt(baseStride: Double, actualSpeed: Double): Double =
        baseStride * (0.8 + 0.2 * actualSpeed / 0.9)

    fun baseSpeedForRate(stepsPerSec: Double, baseStride: Double): Double {
        val denom = 1.0 - stepsPerSec * baseStride * 0.2 / 0.9
        if (denom <= 0.0) return Double.POSITIVE_INFINITY
        val actualSpeed = stepsPerSec * baseStride * 0.8 / denom
        return actualSpeed / EFFICIENCY
    }

    fun stepsPerSecAt(baseSpeed: Double, baseStride: Double): Double {
        val actualSpeed = baseSpeed * EFFICIENCY
        return actualSpeed / strideAt(baseStride, actualSpeed)
    }

    fun plan(
        targetSteps: Long,
        minutes: Double,
        routeLength: Double,
        baseStride: Double = MEAN_STRIDE,
    ): PacePlan? {
        if (routeLength <= 0.0 || targetSteps <= 0L || minutes <= 0.0 || baseStride <= 0.0) return null
        val requiredRate = targetSteps.toDouble() / (minutes * 60.0)
        val rawSpeed = baseSpeedForRate(requiredRate, baseStride)
        val (speed, clamp) = when {
            rawSpeed > MAX_SPEED -> MAX_SPEED to PaceClamp.TOO_FAST
            rawSpeed < MIN_SPEED -> MIN_SPEED to PaceClamp.TOO_SLOW
            else -> rawSpeed to PaceClamp.NONE
        }
        val actualRate = stepsPerSecAt(speed, baseStride)
        val estimatedMinutes = targetSteps.toDouble() / actualRate / 60.0
        val distance = targetSteps.toDouble() * strideAt(baseStride, speed * EFFICIENCY)
        val laps = distance / routeLength
        return PacePlan(
            speed = speed,
            rawSpeed = rawSpeed,
            clamp = clamp,
            estimatedMinutes = estimatedMinutes,
            distance = distance,
            laps = laps,
        )
    }
}

class PaceAdjuster(
    initialSpeed: Double,
    private val targetSteps: Long,
    private val targetSeconds: Double,
    private val baseStride: Double,
) {
    var speed: Double = initialSpeed.coerceIn(TargetPace.MIN_SPEED, TargetPace.MAX_SPEED)
        private set

    private var elapsedWalkingSec: Double = 0.0
    private var sinceLastAdjustSec: Double = 0.0

    fun onTick(walkingDtSec: Double, stepsSoFar: Long): Double {
        if (walkingDtSec <= 0.0) return speed
        elapsedWalkingSec += walkingDtSec
        sinceLastAdjustSec += walkingDtSec
        if (sinceLastAdjustSec >= TargetPace.ADJUST_PERIOD_SEC) {
            sinceLastAdjustSec = 0.0
            val remainingSec = targetSeconds - elapsedWalkingSec
            val remainingSteps = maxOf(0L, targetSteps - stepsSoFar)
            val targetSpeed = if (remainingSec <= 0.0) {
                TargetPace.MAX_SPEED
            } else {
                TargetPace.baseSpeedForRate(remainingSteps.toDouble() / remainingSec, baseStride)
            }
            val minNext = speed * (1.0 - TargetPace.MAX_ADJUST)
            val maxNext = speed * (1.0 + TargetPace.MAX_ADJUST)
            speed = targetSpeed.coerceIn(minNext, maxNext).coerceIn(TargetPace.MIN_SPEED, TargetPace.MAX_SPEED)
        }
        return speed
    }
}
