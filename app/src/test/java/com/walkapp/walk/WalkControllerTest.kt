package com.walkapp.walk

import com.walkapp.geo.GeoMath
import com.walkapp.geo.LatLng
import com.walkapp.mock.LocationSink
import com.walkapp.route.Route
import com.walkapp.steps.DailyStepsStore
import com.walkapp.steps.KeyValueStorage
import com.walkapp.steps.StepSegment
import com.walkapp.steps.StepsSink
import com.walkapp.steps.StepsWriter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.random.Random

@OptIn(ExperimentalCoroutinesApi::class)
class WalkControllerTest {

    private val origin = LatLng(25.0478, 121.5170)

    private fun straight(meters: Double) =
        Route(listOf(origin, GeoMath.offset(origin, 90.0, meters)))

    private class FakeSink(
        private val startThrows: Boolean = false,
        private val stopThrows: Boolean = false,
        private val startException: Throwable? = if (startThrows) SecurityException("not mock app") else null,
        private val throwOnPushNumber: Int = -1,
        private val pushException: Throwable = SecurityException("revoked"),
    ) : LocationSink {
        val pushed = mutableListOf<WalkSample>()
        var started = 0
        var stopped = 0
        private var pushCalls = 0

        override fun start() {
            started++
            startException?.let { throw it }
        }

        override fun push(sample: WalkSample) {
            pushCalls++
            if (pushCalls == throwOnPushNumber) throw pushException
            pushed.add(sample)
        }

        override fun stop() {
            stopped++
            if (stopThrows) error("test provider already removed")
        }
    }

    @Test
    fun start_pushesOncePerSecond() = runTest {
        val sink = FakeSink()
        val repo = WalkRepository()
        val controller = WalkController(sink, repo, backgroundScope, Random(1))
        controller.start(straight(1000.0))
        advanceTimeBy(5_000)
        runCurrent()
        assertEquals(5, sink.pushed.size)
        assertEquals(WalkStatus.WALKING, repo.state.value.status)
        assertEquals(1, sink.started)
        assertEquals(1000.0, repo.state.value.total, 1.0)
    }

    @Test
    fun pause_keepsPushingSamePlace() = runTest {
        val sink = FakeSink()
        val repo = WalkRepository()
        val controller = WalkController(sink, repo, backgroundScope, Random(2))
        controller.start(straight(1000.0))
        advanceTimeBy(5_000)
        runCurrent()
        controller.pause()
        val before = sink.pushed.size
        val distBefore = sink.pushed.last().distanceAlong
        advanceTimeBy(3_000)
        runCurrent()
        assertEquals(WalkStatus.PAUSED, repo.state.value.status)
        assertEquals(before + 3, sink.pushed.size)
        sink.pushed.drop(before).forEach { assertEquals(distBefore, it.distanceAlong, 1e-9) }
    }

    @Test
    fun arrives_statusArrivedAndKeepsPushing() = runTest {
        val sink = FakeSink()
        val repo = WalkRepository()
        val controller = WalkController(sink, repo, backgroundScope, Random(3))
        controller.start(straight(5.0))
        advanceTimeBy(20_000)
        runCurrent()
        assertEquals(WalkStatus.ARRIVED, repo.state.value.status)
        assertEquals(0.0, repo.state.value.remaining, 1e-9)
        assertEquals(20, sink.pushed.size)
        advanceTimeBy(3_000)
        runCurrent()
        assertEquals(23, sink.pushed.size)
        assertTrue(sink.pushed.last().arrived)
    }

    @Test
    fun stop_callsSinkStopAndIdle() = runTest {
        val sink = FakeSink()
        val repo = WalkRepository()
        val controller = WalkController(sink, repo, backgroundScope, Random(4))
        controller.start(straight(1000.0))
        advanceTimeBy(3_000)
        runCurrent()
        controller.stop()
        val count = sink.pushed.size
        advanceTimeBy(5_000)
        runCurrent()
        assertEquals(count, sink.pushed.size)
        assertEquals(1, sink.stopped)
        assertEquals(WalkStatus.IDLE, repo.state.value.status)
        assertNull(repo.state.value.error)
    }

    @Test
    fun sinkStartThrows_idleWithError() = runTest {
        val sink = FakeSink(startThrows = true)
        val repo = WalkRepository()
        val controller = WalkController(sink, repo, backgroundScope, Random(5))
        controller.start(straight(1000.0))
        advanceTimeBy(3_000)
        runCurrent()
        assertEquals(WalkStatus.IDLE, repo.state.value.status)
        assertEquals("MOCK_NOT_ALLOWED", repo.state.value.error)
        assertEquals(0, sink.pushed.size)
    }

    @Test
    fun sinkThrowsSecurityException_stopsWithError() = runTest {
        val sink = FakeSink(throwOnPushNumber = 3)
        val repo = WalkRepository()
        val controller = WalkController(sink, repo, backgroundScope, Random(6))
        controller.start(straight(1000.0))
        advanceTimeBy(10_000)
        runCurrent()
        assertEquals(WalkStatus.IDLE, repo.state.value.status)
        assertEquals("MOCK_NOT_ALLOWED", repo.state.value.error)
        assertEquals(2, sink.pushed.size)
        assertEquals(1, sink.stopped)
    }

    @Test
    fun sinkPushThrowsIllegalArgument_stopsWithMockFailed() = runTest {
        val sink = FakeSink(
            throwOnPushNumber = 3,
            pushException = IllegalArgumentException("bad provider"),
        )
        val repo = WalkRepository()
        val controller = WalkController(sink, repo, backgroundScope, Random(6))
        controller.start(straight(1000.0))
        advanceTimeBy(10_000)
        runCurrent()
        assertEquals(WalkStatus.IDLE, repo.state.value.status)
        assertEquals("MOCK_FAILED", repo.state.value.error)
        assertEquals(2, sink.pushed.size)
        assertEquals(1, sink.stopped)
    }

    @Test
    fun sinkStartThrowsIllegalArgument_callsSinkStopAndIdle() = runTest {
        val sink = FakeSink(startException = IllegalArgumentException("bad provider"))
        val repo = WalkRepository()
        val controller = WalkController(sink, repo, backgroundScope, Random(5))
        controller.start(straight(1000.0))
        advanceTimeBy(3_000)
        runCurrent()
        assertEquals(WalkStatus.IDLE, repo.state.value.status)
        assertEquals("MOCK_FAILED", repo.state.value.error)
        assertEquals(0, sink.pushed.size)
        assertEquals(1, sink.stopped)
    }

    @Test
    fun resumeAfterLongPause_noJump() = runTest {
        val sink = FakeSink()
        val repo = WalkRepository()
        val controller = WalkController(sink, repo, backgroundScope, Random(7))
        controller.start(straight(1000.0))
        advanceTimeBy(5_000)
        runCurrent()
        controller.pause()
        advanceTimeBy(600_000)
        runCurrent()
        val last = sink.pushed.last()
        val countBefore = sink.pushed.size
        controller.resume()
        advanceTimeBy(1_000)
        runCurrent()
        assertEquals(countBefore + 1, sink.pushed.size)
        val next = sink.pushed.last()
        assertEquals(WalkStatus.WALKING, repo.state.value.status)
        val moved = GeoMath.distance(last.latLng, next.latLng)
        assertTrue("moved $moved", moved <= 0.9 * 1.15 + 0.3 + 1e-6)
    }

    private class InMemoryStorage : KeyValueStorage {
        private val strings = HashMap<String, String>()
        private val longs = HashMap<String, Long>()

        override fun getString(key: String): String? = strings[key]

        override fun getLong(key: String, default: Long): Long = longs[key] ?: default

        override fun putString(key: String, value: String) {
            strings[key] = value
        }

        override fun putLong(key: String, value: Long) {
            longs[key] = value
        }
    }

    private class FakeStepsSink : StepsSink {
        val written = mutableListOf<StepSegment>()

        override suspend fun write(segments: List<StepSegment>) {
            written.addAll(segments)
        }
    }

    private fun createStepsWriter(stepsSink: StepsSink): StepsWriter {
        val store = DailyStepsStore(InMemoryStorage()) { LocalDate.of(1970, 1, 1) }
        return StepsWriter(stepsSink, store, ZoneOffset.UTC, onWarning = {})
    }

    @Test
    fun writesSegmentAfter60s() = runTest {
        val sink = FakeSink()
        val repo = WalkRepository()
        val stepsSink = FakeStepsSink()
        val controller = WalkController(
            sink = sink,
            repo = repo,
            scope = backgroundScope,
            random = Random(1),
            stepsWriter = createStepsWriter(stepsSink),
            writeScope = backgroundScope,
            nowMillis = { currentTime },
            zone = ZoneOffset.UTC,
        )
        controller.start(straight(1000.0))
        advanceTimeBy(61_000)
        runCurrent()
        assertEquals(1, stepsSink.written.size)
        assertTrue(stepsSink.written.first().steps > 0)
    }

    @Test
    fun pause_flushesPartialSegment() = runTest {
        val sink = FakeSink()
        val repo = WalkRepository()
        val stepsSink = FakeStepsSink()
        val controller = WalkController(
            sink = sink,
            repo = repo,
            scope = backgroundScope,
            random = Random(2),
            stepsWriter = createStepsWriter(stepsSink),
            writeScope = backgroundScope,
            nowMillis = { currentTime },
            zone = ZoneOffset.UTC,
        )
        controller.start(straight(1000.0))
        advanceTimeBy(20_000)
        runCurrent()
        controller.pause()
        runCurrent()
        assertEquals(1, stepsSink.written.size)
        assertTrue(stepsSink.written.first().steps > 0)
        advanceTimeBy(30_000)
        runCurrent()
        assertEquals(1, stepsSink.written.size)
    }

    @Test
    fun arrive_flushesOnce() = runTest {
        val sink = FakeSink()
        val repo = WalkRepository()
        val stepsSink = FakeStepsSink()
        val controller = WalkController(
            sink = sink,
            repo = repo,
            scope = backgroundScope,
            random = Random(3),
            stepsWriter = createStepsWriter(stepsSink),
            writeScope = backgroundScope,
            nowMillis = { currentTime },
            zone = ZoneOffset.UTC,
        )
        controller.start(straight(20.0))
        advanceTimeBy(40_000)
        runCurrent()
        assertEquals(WalkStatus.ARRIVED, repo.state.value.status)
        assertEquals(1, stepsSink.written.size)
        assertTrue(stepsSink.written.first().steps > 0)
        advanceTimeBy(10_000)
        runCurrent()
        assertEquals(1, stepsSink.written.size)
    }

    @Test
    fun stop_flushesViaWriteScope() = runTest {
        val sink = FakeSink()
        val repo = WalkRepository()
        val stepsSink = FakeStepsSink()
        val controllerScope = CoroutineScope(Job() + StandardTestDispatcher(testScheduler))
        val writeScope = CoroutineScope(SupervisorJob() + StandardTestDispatcher(testScheduler))
        val controller = WalkController(
            sink = sink,
            repo = repo,
            scope = controllerScope,
            random = Random(4),
            stepsWriter = createStepsWriter(stepsSink),
            writeScope = writeScope,
            nowMillis = { currentTime },
            zone = ZoneOffset.UTC,
        )
        controller.start(straight(1000.0))
        advanceTimeBy(20_000)
        runCurrent()
        controller.stop()
        controllerScope.cancel()
        advanceUntilIdle()
        assertEquals(1, stepsSink.written.size)
        assertTrue(stepsSink.written.first().steps > 0)
        writeScope.cancel()
    }

    @Test
    fun firstTick_usesDeltaFromZero() = runTest {
        val sink = FakeSink()
        val repo = WalkRepository()
        val stepsSink = FakeStepsSink()
        val controller = WalkController(
            sink = sink,
            repo = repo,
            scope = backgroundScope,
            random = Random(5),
            stepsWriter = createStepsWriter(stepsSink),
            writeScope = backgroundScope,
            nowMillis = { currentTime },
            zone = ZoneOffset.UTC,
        )
        controller.start(straight(1000.0))
        advanceTimeBy(1_000)
        runCurrent()
        controller.stop()
        runCurrent()
        assertEquals(1, stepsSink.written.size)
        assertTrue("steps=${stepsSink.written.first().steps}", stepsSink.written.first().steps in 1..3)
    }

    @Test
    fun stopWithError_flushesPartialSegmentOnce() = runTest {
        val sink = FakeSink(throwOnPushNumber = 5)
        val repo = WalkRepository()
        val stepsSink = FakeStepsSink()
        val controller = WalkController(
            sink = sink,
            repo = repo,
            scope = backgroundScope,
            random = Random(6),
            stepsWriter = createStepsWriter(stepsSink),
            writeScope = backgroundScope,
            nowMillis = { currentTime },
            zone = ZoneOffset.UTC,
        )
        controller.start(straight(1000.0))
        advanceTimeBy(10_000)
        runCurrent()
        assertEquals("MOCK_NOT_ALLOWED", repo.state.value.error)
        assertEquals(1, stepsSink.written.size)
        assertTrue(stepsSink.written.first().steps > 0)
        controller.pause()
        controller.stop()
        runCurrent()
        assertEquals(1, stepsSink.written.size)
    }

    @Test
    fun restart_flushesPreviousPartialSegment() = runTest {
        val sink = FakeSink()
        val repo = WalkRepository()
        val stepsSink = FakeStepsSink()
        val controller = WalkController(
            sink = sink,
            repo = repo,
            scope = backgroundScope,
            random = Random(7),
            stepsWriter = createStepsWriter(stepsSink),
            writeScope = backgroundScope,
            nowMillis = { currentTime },
            zone = ZoneOffset.UTC,
        )
        controller.start(straight(1000.0))
        advanceTimeBy(20_000)
        runCurrent()
        controller.start(straight(500.0))
        runCurrent()
        assertEquals(1, stepsSink.written.size)
        assertTrue(stepsSink.written.first().steps > 0)
    }

    @Test
    fun target_shortRoute_pingPongsUntilSteps() = runTest {
        val sink = FakeSink()
        val repo = WalkRepository()
        val controller = WalkController(
            sink = sink,
            repo = repo,
            scope = backgroundScope,
            random = Random(10),
            nowMillis = { currentTime },
            zone = ZoneOffset.UTC,
        )
        controller.start(straight(100.0), PaceTarget(500L, 5.0))
        advanceTimeBy(15 * 60_000L)
        runCurrent()
        val state = repo.state.value
        assertEquals(WalkStatus.ARRIVED, state.status)
        assertEquals(0.0, state.remaining, 1e-9)
        assertTrue("steps=${state.steps}", state.steps in 500L..503L)
        assertTrue("distanceAlong=${sink.pushed.last().distanceAlong}", sink.pushed.last().distanceAlong > 100.0)
        assertEquals(500L, state.targetSteps)
    }

    @Test
    fun target_longRoute_stopsAtTargetBeforeEnd() = runTest {
        val sink = FakeSink()
        val repo = WalkRepository()
        val controller = WalkController(
            sink = sink,
            repo = repo,
            scope = backgroundScope,
            random = Random(11),
            nowMillis = { currentTime },
            zone = ZoneOffset.UTC,
        )
        controller.start(straight(5000.0), PaceTarget(300L, 5.0))
        advanceTimeBy(15 * 60_000L)
        runCurrent()
        assertEquals(WalkStatus.ARRIVED, repo.state.value.status)
        assertTrue("distanceAlong=${sink.pushed.last().distanceAlong}", sink.pushed.last().distanceAlong < 5000.0)
        assertTrue("steps=${repo.state.value.steps}", repo.state.value.steps in 300L..303L)
        assertEquals(0.0, repo.state.value.remaining, 1e-9)
    }

    @Test
    fun target_afterArrival_noMoreMovementOrSteps() = runTest {
        val sink = FakeSink()
        val repo = WalkRepository()
        val controller = WalkController(
            sink = sink,
            repo = repo,
            scope = backgroundScope,
            random = Random(12),
            nowMillis = { currentTime },
            zone = ZoneOffset.UTC,
        )
        controller.start(straight(100.0), PaceTarget(500L, 5.0))
        advanceTimeBy(15 * 60_000L)
        runCurrent()
        assertEquals(WalkStatus.ARRIVED, repo.state.value.status)
        val countBefore = sink.pushed.size
        val distBefore = sink.pushed.last().distanceAlong
        val stepsBefore = repo.state.value.steps

        advanceTimeBy(10_000L)
        runCurrent()
        assertEquals(countBefore + 10, sink.pushed.size)
        assertEquals(distBefore, sink.pushed.last().distanceAlong, 1e-9)
        assertEquals(stepsBefore, repo.state.value.steps)
    }

    @Test
    fun target_pause_doesNotCountStepsOrTime() = runTest {
        val sink = FakeSink()
        val repo = WalkRepository()
        val controller = WalkController(
            sink = sink,
            repo = repo,
            scope = backgroundScope,
            random = Random(13),
            nowMillis = { currentTime },
            zone = ZoneOffset.UTC,
        )
        controller.start(straight(1000.0), PaceTarget(3000L, 30.0))
        advanceTimeBy(30_000L)
        runCurrent()
        controller.pause()
        val stepsAtPause = repo.state.value.steps
        val speedAtPause = repo.state.value.speed
        assertTrue("stepsAtPause=$stepsAtPause", stepsAtPause > 0L)

        advanceTimeBy(120_000L)
        runCurrent()
        assertEquals(WalkStatus.PAUSED, repo.state.value.status)
        assertEquals(stepsAtPause, repo.state.value.steps)
        assertEquals(speedAtPause, repo.state.value.speed, 1e-9)

        controller.resume()
        advanceTimeBy(30_000L)
        runCurrent()
        assertEquals(WalkStatus.WALKING, repo.state.value.status)
        assertTrue("stepsAfterResume=${repo.state.value.steps}", repo.state.value.steps > stepsAtPause)
    }

    @Test
    fun target_withStepsWriter_writtenTotalMatchesSteps() = runTest {
        val sink = FakeSink()
        val repo = WalkRepository()
        val stepsSink = FakeStepsSink()
        val controller = WalkController(
            sink = sink,
            repo = repo,
            scope = backgroundScope,
            random = Random(14),
            stepsWriter = createStepsWriter(stepsSink),
            writeScope = backgroundScope,
            nowMillis = { currentTime },
            zone = ZoneOffset.UTC,
        )
        controller.start(straight(100.0), PaceTarget(500L, 5.0))
        advanceTimeBy(15 * 60_000L)
        runCurrent()
        assertEquals(WalkStatus.ARRIVED, repo.state.value.status)
        val writtenTotal = stepsSink.written.sumOf { it.steps }
        assertEquals(repo.state.value.steps, writtenTotal)
    }

    @Test
    fun start_manual_initialState() = runTest {
        val repo = WalkRepository()
        repo.baseSpeed.value = 1.1
        val controller = WalkController(FakeSink(), repo, backgroundScope, Random(30))
        val route = straight(400.0)
        controller.start(route)
        assertEquals(
            WalkState(
                status = WalkStatus.WALKING,
                current = origin,
                remaining = route.totalLength,
                total = route.totalLength,
                steps = 0L,
                targetSteps = null,
                speed = 1.1,
            ),
            repo.state.value,
        )
    }

    @Test
    fun start_target_initialState() = runTest {
        val repo = WalkRepository()
        val controller = WalkController(FakeSink(), repo, backgroundScope, Random(31))
        val route = straight(100.0)
        controller.start(route, PaceTarget(500L, 5.0))

        val baseStride = 0.65 + Random(31).nextDouble() * 0.10
        val plan = TargetPace.plan(500L, 5.0, route.totalLength, baseStride)!!
        val expectedRemaining = route.pingPong(plan.distance * 1.3).totalLength
        assertEquals(
            WalkState(
                status = WalkStatus.WALKING,
                current = origin,
                remaining = expectedRemaining,
                total = route.totalLength,
                steps = 0L,
                targetSteps = 500L,
                speed = plan.speed,
            ),
            repo.state.value,
        )
        assertTrue("remaining=$expectedRemaining", expectedRemaining > route.totalLength)
    }

    @Test
    fun start_targetWithInvalidPlan_fallsBackToManual() = runTest {
        val repo = WalkRepository()
        repo.baseSpeed.value = 0.8
        val controller = WalkController(FakeSink(), repo, backgroundScope, Random(32))
        val route = straight(300.0)
        controller.start(route, PaceTarget(500L, 0.0))
        val state = repo.state.value
        assertEquals(WalkStatus.WALKING, state.status)
        assertNull(state.targetSteps)
        assertEquals(route.totalLength, state.remaining, 1e-9)
        assertEquals(0.8, state.speed, 1e-9)
    }

    @Test
    fun hold_pushesImmediatelyThenEverySecond() = runTest {
        val sink = FakeSink()
        val repo = WalkRepository()
        val controller = WalkController(sink, repo, backgroundScope, Random(40))
        val target = LatLng(25.033, 121.5654)

        controller.hold(target)
        runCurrent()
        assertEquals(1, sink.pushed.size)

        advanceTimeBy(5_000)
        runCurrent()
        assertEquals(6, sink.pushed.size)
        val state = repo.state.value
        assertEquals(WalkStatus.HOLDING, state.status)
        assertEquals(target, state.anchor)
        assertTrue(GeoMath.distance(target, state.current!!) <= 1.5)
        assertEquals(1, sink.started)
    }

    @Test
    fun hold_whileWalking_flushesStepsThenStopsCounting() = runTest {
        val sink = FakeSink()
        val repo = WalkRepository()
        val stepsSink = FakeStepsSink()
        val controller = WalkController(
            sink = sink,
            repo = repo,
            scope = backgroundScope,
            random = Random(41),
            stepsWriter = createStepsWriter(stepsSink),
            writeScope = backgroundScope,
            nowMillis = { currentTime },
            zone = ZoneOffset.UTC,
        )
        val target = LatLng(25.033, 121.5654)

        controller.start(straight(1000.0))
        advanceTimeBy(30_000)
        runCurrent()

        controller.hold(target)
        runCurrent()
        assertTrue(stepsSink.written.sumOf { it.steps } > 0L)
        val segmentsAfterHold = stepsSink.written.size

        advanceTimeBy(10_000)
        runCurrent()
        assertEquals(segmentsAfterHold, stepsSink.written.size)
        assertEquals(0, sink.stopped)
        assertTrue(GeoMath.distance(target, sink.pushed.last().latLng) <= 1.5)
    }

    @Test
    fun hold_twice_movesAnchorAndKeepsOnePushPerSecond() = runTest {
        val sink = FakeSink()
        val repo = WalkRepository()
        val controller = WalkController(sink, repo, backgroundScope, Random(42))
        val p1 = LatLng(25.033, 121.5654)
        val p2 = LatLng(25.040, 121.5700)

        controller.hold(p1)
        controller.hold(p2)
        runCurrent()
        val countBefore = sink.pushed.size

        advanceTimeBy(5_000)
        runCurrent()
        assertEquals(countBefore + 5, sink.pushed.size)
        assertEquals(p2, repo.state.value.anchor)
        assertTrue(GeoMath.distance(p2, sink.pushed.last().latLng) <= 1.5)
    }

    @Test
    fun hold_thenStop_releasesSink() = runTest {
        val sink = FakeSink()
        val repo = WalkRepository()
        val controller = WalkController(sink, repo, backgroundScope, Random(43))
        val target = LatLng(25.033, 121.5654)

        controller.hold(target)
        runCurrent()
        controller.stop()
        assertEquals(1, sink.stopped)
        assertEquals(WalkStatus.IDLE, repo.state.value.status)

        val count = sink.pushed.size
        advanceTimeBy(5_000)
        runCurrent()
        assertEquals(count, sink.pushed.size)
    }

    @Test
    fun hold_thenStart_walksFromRouteStart() = runTest {
        val sink = FakeSink()
        val repo = WalkRepository()
        val controller = WalkController(sink, repo, backgroundScope, Random(44))

        controller.hold(origin)
        runCurrent()
        controller.start(straight(1000.0))
        assertEquals(WalkStatus.WALKING, repo.state.value.status)
        val countBefore = sink.pushed.size

        advanceTimeBy(5_000)
        runCurrent()
        assertEquals(countBefore + 5, sink.pushed.size)
        val firstWalkSample = sink.pushed[countBefore]
        assertTrue(GeoMath.distance(origin, firstWalkSample.latLng) <= 5.0)
    }

    @Test
    fun hold_startThrowsSecurity_setsMockNotAllowed() = runTest {
        val sink = FakeSink(startThrows = true)
        val repo = WalkRepository()
        val controller = WalkController(sink, repo, backgroundScope, Random(45))

        controller.hold(LatLng(25.033, 121.5654))
        runCurrent()
        assertEquals("MOCK_NOT_ALLOWED", repo.state.value.error)
        assertEquals(WalkStatus.IDLE, repo.state.value.status)
        assertTrue(sink.pushed.isEmpty())
    }

    @Test
    fun hold_pushThrowsRuntime_setsMockFailed() = runTest {
        val sink = FakeSink(
            throwOnPushNumber = 3,
            pushException = IllegalStateException("push failed"),
        )
        val repo = WalkRepository()
        val controller = WalkController(sink, repo, backgroundScope, Random(46))

        controller.hold(LatLng(25.033, 121.5654))
        advanceTimeBy(5_000)
        runCurrent()
        assertEquals("MOCK_FAILED", repo.state.value.error)
        assertEquals(WalkStatus.IDLE, repo.state.value.status)
        assertEquals(1, sink.stopped)
    }

    @Test
    fun automatic_callsOnArrivedOnceWithSteps() = runTest {
        val sink = FakeSink()
        val repo = WalkRepository()
        val controller = WalkController(
            sink = sink,
            repo = repo,
            scope = backgroundScope,
            random = Random(51),
            nowMillis = { currentTime },
            zone = ZoneOffset.UTC,
        )
        val arrivedCalls = mutableListOf<Long>()
        controller.start(
            route = straight(100.0),
            target = PaceTarget(50L, 1.0),
            onAutoArrived = { arrivedCalls.add(it) },
        )

        advanceTimeBy(3 * 60_000L)
        runCurrent()
        assertEquals(WalkStatus.IDLE, repo.state.value.status)
        assertEquals(1, arrivedCalls.size)
        assertTrue("steps=${arrivedCalls.single()}", arrivedCalls.single() >= 50L)

        advanceTimeBy(60_000L)
        runCurrent()
        assertEquals(1, arrivedCalls.size)
    }

    @Test
    fun automatic_stopFailureStillReleasesRun() = runTest {
        val repo = WalkRepository()
        val sink = FakeSink(stopThrows = true)
        val controller = WalkController(sink, repo, backgroundScope, Random(55))
        var arrivals = 0
        controller.start(straight(100.0), PaceTarget(50L, 1.0), onAutoArrived = { arrivals++ })
        advanceTimeBy(180_000L)
        assertEquals(1, arrivals)
        assertEquals(1, sink.stopped)
        assertEquals(WalkStatus.IDLE, repo.state.value.status)
    }

    @Test
    fun automatic_releasesSinkAndStopsPushing() = runTest {
        val sink = FakeSink()
        val repo = WalkRepository()
        val controller = WalkController(
            sink = sink,
            repo = repo,
            scope = backgroundScope,
            random = Random(52),
            nowMillis = { currentTime },
            zone = ZoneOffset.UTC,
        )
        controller.start(straight(100.0), PaceTarget(50L, 1.0), onAutoArrived = {})

        for (sec in 1..180) {
            advanceTimeBy(1_000L)
            runCurrent()
            if (repo.state.value.status == WalkStatus.IDLE) break
        }
        assertEquals(WalkStatus.IDLE, repo.state.value.status)
        val countAtArrival = sink.pushed.size

        advanceTimeBy(10_000L)
        runCurrent()
        val delta = sink.pushed.size - countAtArrival
        assertEquals(0, delta)
        controller.stop()
        assertEquals(1, sink.stopped)
    }

    @Test
    fun automatic_noStepsWrittenAfterArrival() = runTest {
        val sink = FakeSink()
        val repo = WalkRepository()
        val stepsSink = FakeStepsSink()
        val controller = WalkController(
            sink = sink,
            repo = repo,
            scope = backgroundScope,
            random = Random(53),
            stepsWriter = createStepsWriter(stepsSink),
            writeScope = backgroundScope,
            nowMillis = { currentTime },
            zone = ZoneOffset.UTC,
        )
        controller.start(straight(100.0), PaceTarget(50L, 1.0), onAutoArrived = {})

        advanceTimeBy(3 * 60_000L)
        runCurrent()
        assertEquals(WalkStatus.IDLE, repo.state.value.status)
        val stepsAtArrival = stepsSink.written.sumOf { it.steps }
        assertTrue("stepsAtArrival=$stepsAtArrival", stepsAtArrival >= 50L)

        advanceTimeBy(60_000L)
        runCurrent()
        assertEquals(stepsAtArrival, stepsSink.written.sumOf { it.steps })
    }

    @Test
    fun manualTarget_staysArrived() = runTest {
        val sink = FakeSink()
        val repo = WalkRepository()
        val controller = WalkController(
            sink = sink,
            repo = repo,
            scope = backgroundScope,
            random = Random(54),
            nowMillis = { currentTime },
            zone = ZoneOffset.UTC,
        )
        controller.start(straight(100.0), PaceTarget(50L, 1.0))

        advanceTimeBy(3 * 60_000L)
        runCurrent()
        assertEquals(WalkStatus.ARRIVED, repo.state.value.status)
    }

    @Test fun scheduledReturnPassesStepGoalAndFinishesAtExactOrigin() = runTest {
        val sink = FakeSink()
        val repo = WalkRepository()
        val controller = WalkController(sink, repo, backgroundScope, Random(7), nowMillis = { currentTime })
        val route = Route(listOf(origin, GeoMath.offset(origin, 90.0, 4800.0), origin))
        val arrivals = mutableListOf<Long>()
        controller.start(route, returnSpeed = 1.5, onAutoArrived = { arrivals.add(it) })
        advanceTimeBy(5000)
        controller.pause()
        val paused = repo.state.value.remaining
        advanceTimeBy(5000)
        assertEquals(paused, repo.state.value.remaining, 0.0)
        repo.baseSpeed.value = 0.5
        controller.resume()
        advanceTimeBy(6000000)
        assertEquals(WalkStatus.WALKING, repo.state.value.status)
        assertEquals(1.5, repo.state.value.speed, 0.0)
        assertTrue(repo.state.value.steps > 10000)
        advanceTimeBy(3000000)
        assertTrue(arrivals.single() > 10000)
        assertTrue(sink.pushed.any { GeoMath.distance(origin, it.latLng) > 4795.0 })
        assertEquals(origin, sink.pushed.last().latLng)
        assertEquals(0.0, sink.pushed.last().speed, 0.0)
        assertEquals(1, sink.stopped)
        assertEquals(WalkStatus.IDLE, repo.state.value.status)
        controller.start(straight(50.0))
        advanceTimeBy(3000)
        assertEquals(0.5, repo.state.value.speed, 0.0)
        controller.stop()
    }

    @Test fun returnHoldKeepsExactFixWithoutWritingOrRestartingProvider() = runTest {
        val sink = FakeSink()
        val repo = WalkRepository()
        val steps = FakeStepsSink()
        val controller = WalkController(
            sink, repo, backgroundScope, Random(53), stepsWriter = createStepsWriter(steps),
            writeScope = backgroundScope, nowMillis = { currentTime }, zone = ZoneOffset.UTC,
        )
        val loop = Route(straight(25.0).points + origin)
        val arrivals = mutableListOf<Long>()
        controller.start(loop, returnSpeed = 1.5, holdAtOrigin = true) { arrivals.add(it) }
        advanceTimeBy(90_000)
        val held = repo.state.value
        assertEquals(WalkStatus.HOLDING, held.status)
        assertTrue(held.holdingAtOrigin)
        assertEquals(origin, held.anchor)
        assertTrue(held.steps > 0)
        assertEquals(held.steps, steps.written.sumOf { it.steps })
        val writes = steps.written.toList()
        val before = sink.pushed.size
        advanceTimeBy(180_000)
        assertEquals(held, repo.state.value)
        assertEquals(listOf(held.steps), arrivals)
        assertEquals(writes, steps.written)
        assertEquals(before + 180, sink.pushed.size)
        assertTrue(sink.pushed.drop(before).all { it.latLng == origin && it.speed == 0.0 })
        assertEquals(0, sink.stopped)
        controller.start(loop, returnSpeed = 1.5, holdAtOrigin = true) { arrivals.add(it) }
        assertEquals(1, sink.started)
        assertEquals(0L, repo.state.value.steps)
        advanceTimeBy(90_000)
        assertEquals(2, arrivals.size)
        controller.stop()
        val finalCount = sink.pushed.size
        advanceTimeBy(5000)
        assertEquals(finalCount, sink.pushed.size)
        assertEquals(1, sink.stopped)
        assertEquals(WalkStatus.IDLE, repo.state.value.status)
    }

    @Test fun revokedMockPermissionEndsDailyHold() = runTest {
        val sink = FakeSink(throwOnPushNumber = 60)
        val repo = WalkRepository()
        val controller = WalkController(sink, repo, backgroundScope, Random(1))
        controller.start(Route(straight(5.0).points + origin), returnSpeed = 1.5, holdAtOrigin = true) {}
        advanceTimeBy(30000)
        assertTrue(repo.state.value.holdingAtOrigin)
        advanceTimeBy(35000)
        assertEquals(WalkStatus.IDLE, repo.state.value.status)
        assertEquals("MOCK_NOT_ALLOWED", repo.state.value.error)
        assertEquals(1, sink.stopped)
    }
}
