package com.walkapp.ui

import kotlin.math.abs
import kotlin.math.exp

internal data class MotionPoint(val ms: Long, val x: Float, val y: Float, val z: Float)
internal data class MotionReading(val cycles: Int, val hz: Double?, val points: List<MotionPoint>)

internal class MotionAnalysis {
    private val points = ArrayDeque<MotionPoint>()
    private val gravity = FloatArray(3)
    private val recent = ArrayDeque<Long>()
    private var axis = -1
    private var direction = 1f
    private var reversed = false
    private var cycles = 0
    private var lastDisplay = -100L

    // Select one axis per cycle so simultaneous peaks on different axes count only once.
    fun add(ms: Long, values: FloatArray): MotionReading? {
        if (values.size < 3 || (0..2).any { !values[it].isFinite() }) return null
        val previous = points.lastOrNull()?.ms
        if (previous != null && ms <= previous) return null
        if (previous == null || ms - previous > 500) {
            values.copyInto(gravity, endIndex = 3)
            axis = -1
            recent.clear()
            points.clear()
        }
        val weight = exp(-((ms - (previous ?: ms)) / 600.0)).toFloat()
        val delta = FloatArray(3) { i ->
            gravity[i] += (1 - weight) * (values[i] - gravity[i])
            values[i] - gravity[i]
        }
        points.addLast(MotionPoint(ms, delta[0], delta[1], delta[2]))
        while (ms - points.first().ms > 4000 || points.size > 240) points.removeFirst()
        if (recent.isNotEmpty() && ms - recent.last() > 2000) {
            recent.clear()
            axis = -1
        }
        val strongest = (0..2).maxBy { abs(delta[it]) }
        if (axis < 0 && abs(delta[strongest]) >= THRESHOLD) {
            axis = strongest
            direction = if (delta[axis] > 0) 1f else -1f
            reversed = false
            recent.addLast(ms)
        } else if (axis >= 0) {
            val value = direction * delta[axis]
            if (value <= -THRESHOLD) reversed = true
            if (reversed && value >= THRESHOLD && ms - recent.last() >= 250) {
                cycles++
                reversed = false
                recent.addLast(ms)
                if (recent.size > 5) recent.removeFirst()
                if (abs(delta[strongest]) > 1.5f * abs(value)) {
                    axis = strongest
                    direction = if (delta[axis] > 0) 1f else -1f
                }
            }
        }
        if (ms - lastDisplay < 100) return null
        lastDisplay = ms
        return snapshot()
    }

    fun snapshot(): MotionReading {
        val hz = if (recent.size >= 2) 1000.0 * (recent.size - 1) / (recent.last() - recent.first()) else null
        return MotionReading(cycles, hz, points.toList())
    }

    private companion object {
        const val THRESHOLD = 0.6f // m/s² after filtering the slowly changing gravity component
    }
}
