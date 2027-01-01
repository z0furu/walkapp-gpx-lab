package com.walkapp.walk

import com.walkapp.geo.LatLng
import com.walkapp.mock.LocationSink
import com.walkapp.route.Route
import com.walkapp.steps.StepAccumulator
import com.walkapp.steps.StepSegment
import com.walkapp.steps.StepsWriter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.time.ZoneId
import kotlin.random.Random

class WalkController(
    private val sink: LocationSink,
    private val repo: WalkRepository,
    private val scope: CoroutineScope,
    private val random: Random = Random.Default,
    private val stepsWriter: StepsWriter? = null,
    private val writeScope: CoroutineScope = scope,
    private val nowMillis: () -> Long = System::currentTimeMillis,
    private val zone: ZoneId = ZoneId.systemDefault(),
) {
    private var job: Job? = null
    private var simulator: WalkSimulator? = null
    private var holdSimulator: HoldSimulator? = null
    private var accumulator: StepAccumulator? = null
    private var adjuster: PaceAdjuster? = null
    private var targetSteps: Long? = null
    private var onAutoArrived: ((steps: Long) -> Unit)? = null
    private var lastDistance = 0.0
    private var total = 0.0

    fun start(
        route: Route,
        target: PaceTarget? = null,
        returnSpeed: Double? = null,
        holdAtOrigin: Boolean = false,
        onAutoArrived: ((steps: Long) -> Unit)? = null,
    ) {
        require(!holdAtOrigin || returnSpeed != null)
        require(returnSpeed == null || (target == null && onAutoArrived != null &&
            returnSpeed in TargetPace.MIN_SPEED..TargetPace.MAX_SPEED && route.points.first() == route.points.last()))
        cancelLoop()
        flushSteps()
        val reuseProvider = holdSimulator != null && repo.state.value.holdingAtOrigin
        holdSimulator = null
        this.onAutoArrived = null
        try {
            if (!reuseProvider) sink.start()
        } catch (e: SecurityException) {
            stopWithError("MOCK_NOT_ALLOWED")
            return
        } catch (e: RuntimeException) {
            stopWithError("MOCK_FAILED")
            return
        }

        val targetSetup = target?.let { t ->
            val baseStride = 0.65 + random.nextDouble() * 0.10
            val plan = TargetPace.plan(t.steps, t.minutes, route.totalLength, baseStride)
            plan?.let { Triple(t, baseStride, it) }
        }

        lastDistance = 0.0
        total = route.totalLength

        val simRoute: Route
        val initialSpeed: Double
        if (targetSetup != null) {
            val (t, baseStride, plan) = targetSetup
            simRoute = route.pingPong(plan.distance * 1.3)
            simulator = WalkSimulator(simRoute, random)
            accumulator = StepAccumulator(random, zone, baseStride = baseStride)
            val adj = PaceAdjuster(plan.speed, t.steps, t.minutes * 60.0, baseStride)
            adjuster = adj
            targetSteps = t.steps
            this.onAutoArrived = onAutoArrived
            initialSpeed = adj.speed
        } else {
            simRoute = route
            simulator = WalkSimulator(route, random)
            accumulator = if (returnSpeed != null || stepsWriter != null) StepAccumulator(random, zone) else null
            adjuster = null
            targetSteps = null
            this.onAutoArrived = if (returnSpeed != null) onAutoArrived else null
            initialSpeed = returnSpeed ?: repo.baseSpeed.value
        }
        repo.state.value = WalkState(
            status = WalkStatus.WALKING,
            current = route.points.first(),
            remaining = simRoute.totalLength,
            total = total,
            steps = 0L,
            targetSteps = targetSteps,
            speed = initialSpeed,
            returningToStart = returnSpeed != null,
        )

        job = scope.launch {
            while (isActive) {
                delay(1000)
                if (holdSimulator != null) holdTick() else tick(holdAtOrigin)
            }
        }
    }

    fun hold(point: LatLng, fixed: Boolean = false) {
        cancelLoop()
        flushSteps()
        simulator = null
        accumulator = null
        adjuster = null
        targetSteps = null
        onAutoArrived = null
        lastDistance = 0.0
        total = 0.0
        try {
            sink.start()
        } catch (e: SecurityException) {
            stopWithError("MOCK_NOT_ALLOWED")
            return
        } catch (e: RuntimeException) {
            stopWithError("MOCK_FAILED")
            return
        }

        val sim = HoldSimulator(point, random, fixed)
        holdSimulator = sim
        val first = sim.step(0.0)
        try {
            sink.push(first)
        } catch (e: SecurityException) {
            stopWithError("MOCK_NOT_ALLOWED")
            return
        } catch (e: RuntimeException) {
            stopWithError("MOCK_FAILED")
            return
        }

        repo.state.value = WalkState(
            status = WalkStatus.HOLDING,
            current = first.latLng,
            anchor = point,
        )

        job = scope.launch {
            while (isActive) {
                delay(1000)
                holdTick()
            }
        }
    }

    fun pause() {
        if (repo.state.value.status == WalkStatus.WALKING) {
            repo.state.value = repo.state.value.copy(status = WalkStatus.PAUSED)
            flushSteps()
        }
    }

    fun resume() {
        if (repo.state.value.status == WalkStatus.PAUSED) {
            repo.state.value = repo.state.value.copy(status = WalkStatus.WALKING)
        }
    }

    fun stop() {
        if (job == null) return
        flushSteps()
        release()
    }

    private fun release() {
        cancelLoop()
        runCatching { sink.stop() }
        simulator = null
        holdSimulator = null
        accumulator = null
        adjuster = null
        targetSteps = null
        onAutoArrived = null
        lastDistance = 0.0
        repo.state.value = WalkState()
    }

    private fun holdTick() {
        val sim = holdSimulator ?: return
        val state = repo.state.value
        if (state.status != WalkStatus.HOLDING) return

        val sample = sim.step(1.0)
        try {
            sink.push(sample)
        } catch (e: SecurityException) {
            stopWithError("MOCK_NOT_ALLOWED")
            return
        } catch (e: RuntimeException) {
            stopWithError("MOCK_FAILED")
            return
        }

        repo.state.value = state.copy(current = sample.latLng)
    }

    private fun tick(holdAtOrigin: Boolean) {
        val sim = simulator ?: return
        val state = repo.state.value
        val status = state.status
        if (status == WalkStatus.IDLE) return

        val adj = adjuster
        val goal = targetSteps
        val acc = accumulator
        val sample: WalkSample
        val currentSpeed: Double

        if (adj != null && goal != null && acc != null) {
            val shouldWalk = status == WalkStatus.WALKING && acc.totalSteps < goal
            sample = if (shouldWalk) {
                val speed = adj.onTick(1.0, acc.totalSteps)
                sim.step(1.0, speed, moving = true)
            } else {
                sim.step(1.0, 0.0, moving = false)
            }
            currentSpeed = adj.speed
        } else {
            currentSpeed = if (state.returningToStart) state.speed else repo.baseSpeed.value
            val next = sim.step(1.0, currentSpeed, moving = status == WalkStatus.WALKING)
            sample = if (state.returningToStart && next.arrived) {
                // Suppress simulated lateral drift on the last fix before releasing providers.
                next.copy(latLng = sim.destination, speed = 0.0)
            } else next
        }

        try {
            sink.push(sample)
        } catch (e: SecurityException) {
            stopWithError("MOCK_NOT_ALLOWED")
            return
        } catch (e: RuntimeException) {
            stopWithError("MOCK_FAILED")
            return
        }

        val moved = (sample.distanceAlong - lastDistance).coerceAtLeast(0.0)
        lastDistance = sample.distanceAlong
        acc?.onTick(nowMillis(), moved, 1.0)?.let { submitSegment(it) }

        val arrived = if (goal != null && acc != null) {
            acc.totalSteps >= goal || sample.arrived
        } else {
            sample.arrived
        }
        if (arrived && status != WalkStatus.ARRIVED) {
            flushSteps()
            if (acc != null) {
                onAutoArrived?.let { complete ->
                    onAutoArrived = null
                    complete(acc.totalSteps)
                    if (holdAtOrigin) {
                        // The final fix is already at the origin. Keep the same provider and loop.
                        simulator = null
                        accumulator = null
                        holdSimulator = HoldSimulator(sample.latLng, random, fixed = true)
                        repo.state.value = WalkState(
                            status = WalkStatus.HOLDING,
                            current = sample.latLng,
                            anchor = sample.latLng,
                            holdingAtOrigin = true,
                            steps = acc.totalSteps,
                        )
                    } else {
                        release()
                    }
                    return
                }
            }
        }
        val newStatus = if (arrived) WalkStatus.ARRIVED else status
        repo.state.value = WalkState(
            status = newStatus,
            current = sample.latLng,
            remaining = if (arrived) 0.0 else sample.remaining,
            total = total,
            steps = acc?.totalSteps ?: 0L,
            targetSteps = goal,
            returningToStart = state.returningToStart,
            speed = currentSpeed,
        )
    }

    private fun cancelLoop() {
        job?.cancel()
        job = null
    }

    private fun stopWithError(code: String) {
        cancelLoop()
        flushSteps()
        runCatching { sink.stop() }
        simulator = null
        holdSimulator = null
        accumulator = null
        adjuster = null
        targetSteps = null
        onAutoArrived = null
        lastDistance = 0.0
        repo.state.value = WalkState(error = code)
    }

    private fun flushSteps() {
        accumulator?.flush()?.let { submitSegment(it) }
    }

    private fun submitSegment(segment: StepSegment) {
        val writer = stepsWriter ?: return
        writeScope.launch { writer.submit(segment) }
    }
}
