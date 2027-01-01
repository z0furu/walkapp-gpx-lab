package com.walkapp.auto

import android.util.Log
import kotlin.math.roundToLong

class AutoRunReporter(
    private val log: AutoWalkLog,
    private val nowMillis: () -> Long = System::currentTimeMillis,
) {
    private var currentRun: String? = null
    private var startedAtMillis: Long = 0L

    val active: Boolean
        @Synchronized
        get() = currentRun != null

    @Synchronized
    fun triggered(run: String, steps: Long?, minutes: Int?) {
        safeAppend(
            run = run,
            event = AutoEvent.TRIGGERED,
            fields = mapOf("steps" to steps, "minutes" to minutes),
        )
    }

    @Synchronized
    fun rejected(run: String, reason: String) {
        safeAppend(
            run = run,
            event = AutoEvent.REJECTED,
            fields = mapOf("reason" to reason),
        )
    }

    @Synchronized
    fun started(run: String, routeMeters: Double, targetSteps: Long?, minutes: Int?, returnSpeed: Double? = null) {
        val previous = currentRun
        if (previous != null) {
            safeAppend(
                run = previous,
                event = AutoEvent.STOPPED,
                fields = mapOf("reason" to "SUPERSEDED"),
            )
        }
        currentRun = run
        startedAtMillis = nowMillis()
        safeAppend(
            run = run,
            event = AutoEvent.STARTED,
            fields = if (returnSpeed != null) {
                mapOf("routeMeters" to routeMeters, "returnSpeed" to returnSpeed)
            } else mapOf(
                "routeMeters" to routeMeters,
                "targetSteps" to targetSteps,
                "minutes" to minutes,
            ),
        )
    }

    @Synchronized
    fun arrived(steps: Long) {
        val run = currentRun ?: return
        val elapsedMillis = (nowMillis() - startedAtMillis).coerceAtLeast(0L)
        val elapsedMinutes = ((elapsedMillis / 60_000.0) * 10.0).roundToLong() / 10.0
        currentRun = null
        startedAtMillis = 0L
        safeAppend(
            run = run,
            event = AutoEvent.ARRIVED,
            fields = mapOf("steps" to steps, "elapsedMinutes" to elapsedMinutes),
        )
    }

    @Synchronized
    fun stopped(steps: Long, reason: String = "USER") {
        val run = currentRun ?: return
        currentRun = null
        startedAtMillis = 0L
        safeAppend(
            run = run,
            event = AutoEvent.STOPPED,
            fields = mapOf("steps" to steps, "reason" to reason),
        )
    }

    @Synchronized
    fun error(code: String) {
        val run = currentRun ?: return
        currentRun = null
        startedAtMillis = 0L
        safeAppend(
            run = run,
            event = AutoEvent.ERROR,
            fields = mapOf("code" to code),
        )
    }

    @Synchronized
    fun stepsWarning(message: String) {
        val run = currentRun ?: return
        safeAppend(
            run = run,
            event = AutoEvent.STEPS_WARNING,
            fields = mapOf("message" to message),
        )
    }

    private fun safeAppend(run: String, event: AutoEvent, fields: Map<String, Any?>) {
        try {
            log.append(run, event, fields)
        } catch (e: Exception) {
            Log.w(TAG, "Failed to log auto-walk event $event", e)
        }
    }

    companion object {
        private const val TAG = "AutoRunReporter"
    }
}
