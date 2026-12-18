package org.routelab.manual.steps

import org.routelab.manual.walk.SmoothNoise
import org.routelab.manual.walk.TargetPace
import java.time.Instant
import java.time.ZoneId
import kotlin.math.roundToLong
import kotlin.random.Random

data class StepSegment(
    val startMillis: Long,
    val endMillis: Long,
    val steps: Long,
)

class StepAccumulator(
    random: Random,
    private val zone: ZoneId,
    private val segmentMillis: Long = 60_000L,
    baseStride: Double? = null,
) {
    private val baseStride = baseStride ?: (0.65 + random.nextDouble() * 0.10)
    private val noise = SmoothNoise(0.97, 1.03, 0.01, random)

    var totalSteps: Long = 0L
        private set

    private var carry = 0.0
    private var segStartMillis: Long? = null
    private var segEndMillis: Long = 0L
    private var segSteps: Long = 0L
    private var segNextMidnightMillis: Long = 0L

    fun onTick(nowMillis: Long, movedMeters: Double, dtSec: Double): StepSegment? {
        if (movedMeters <= 0.0 || dtSec <= 0.0) {
            val start = segStartMillis ?: return null
            if (nowMillis >= segNextMidnightMillis || nowMillis - start >= segmentMillis) {
                return emitAndResetSegment()
            }
            return null
        }

        var emitted: StepSegment? = null
        val existingStart = segStartMillis
        if (existingStart != null &&
            (nowMillis > segNextMidnightMillis || nowMillis - existingStart > segmentMillis)
        ) {
            emitted = emitAndResetSegment()
        }

        val speed = movedMeters / dtSec
        val stride = TargetPace.strideAt(baseStride, speed) * noise.next(dtSec)
        val rawSteps = (movedMeters / stride).coerceAtMost(MAX_STEPS_PER_SEC * dtSec)
        carry += rawSteps
        val wholeSteps = carry.toLong()
        carry -= wholeSteps

        if (segStartMillis == null) {
            val tickStart = nowMillis - (dtSec * 1000.0).roundToLong()
            val nowDayStart = startOfDayMillis(nowMillis)
            val start = if (nowMillis > nowDayStart && tickStart < nowDayStart) nowDayStart else tickStart
            segStartMillis = start
            segNextMidnightMillis = nextMidnightMillis(start)
        }
        segEndMillis = nowMillis
        segSteps += wholeSteps
        totalSteps += wholeSteps

        val currentStart = segStartMillis
        if (emitted == null && currentStart != null &&
            (nowMillis >= segNextMidnightMillis || nowMillis - currentStart >= segmentMillis)
        ) {
            emitted = emitAndResetSegment()
        }

        return emitted
    }

    fun flush(): StepSegment? {
        val segment = emitAndResetSegment()
        carry = 0.0
        return segment
    }

    private fun emitAndResetSegment(): StepSegment? {
        val start = segStartMillis
        val end = segEndMillis
        val steps = segSteps
        segStartMillis = null
        segEndMillis = 0L
        segSteps = 0L
        segNextMidnightMillis = 0L
        if (start == null || steps <= 0L || end <= start) return null
        return StepSegment(startMillis = start, endMillis = end, steps = steps)
    }

    private fun startOfDayMillis(epochMillis: Long): Long =
        Instant.ofEpochMilli(epochMillis)
            .atZone(zone)
            .toLocalDate()
            .atStartOfDay(zone)
            .toInstant()
            .toEpochMilli()

    private fun nextMidnightMillis(epochMillis: Long): Long =
        Instant.ofEpochMilli(epochMillis)
            .atZone(zone)
            .toLocalDate()
            .plusDays(1)
            .atStartOfDay(zone)
            .toInstant()
            .toEpochMilli()

    private companion object {
        const val MAX_STEPS_PER_SEC = 140.0 / 60.0
    }
}
