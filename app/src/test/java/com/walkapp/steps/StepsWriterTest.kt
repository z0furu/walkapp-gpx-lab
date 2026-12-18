package com.walkapp.steps

import kotlinx.coroutines.delay
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.atomic.AtomicInteger

class StepsWriterTest {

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

    private class FakeStepsSink(
        private val failures: ArrayDeque<Throwable> = ArrayDeque(),
        private val alwaysFailWith: Throwable? = null,
        private val delayMillis: Long = 0L,
    ) : StepsSink {
        val received = mutableListOf<List<StepSegment>>()
        private val inFlight = AtomicInteger(0)
        var maxInFlight: Int = 0
            private set

        override suspend fun write(segments: List<StepSegment>) {
            val current = inFlight.incrementAndGet()
            if (current > maxInFlight) {
                maxInFlight = current
            }
            try {
                if (delayMillis > 0L) {
                    delay(delayMillis)
                }
                received.add(segments.toList())
                val failure = alwaysFailWith ?: failures.removeFirstOrNull()
                if (failure != null) {
                    throw failure
                }
            } finally {
                inFlight.decrementAndGet()
            }
        }
    }

    private val zone = ZoneId.of("Asia/Taipei")
    private val today = LocalDate.of(2026, 11, 28)
    private val baseMillis = today.atStartOfDay(zone).toInstant().toEpochMilli() + 3_600_000L

    private fun segment(index: Int, steps: Long): StepSegment {
        val start = baseMillis + index * 60_000L
        return StepSegment(startMillis = start, endMillis = start + 60_000L, steps = steps)
    }

    @Test
    fun success_writesAndAddsProgress() = runTest {
        val sink = FakeStepsSink()
        val store = DailyStepsStore(InMemoryStorage()) { today }
        val warnings = mutableListOf<String?>()
        val writer = StepsWriter(sink, store, zone, warnings::add)

        val seg = segment(0, 77L)
        writer.submit(seg)

        assertEquals(1, sink.received.size)
        assertEquals(listOf(seg), sink.received.single())
        assertEquals(77L, store.progress.value.steps)
        assertNull(warnings.last())
    }

    @Test
    fun failure_keepsQueueAndWarns() = runTest {
        val sink = FakeStepsSink(failures = ArrayDeque(listOf(SecurityException("no permission"))))
        val store = DailyStepsStore(InMemoryStorage()) { today }
        val warnings = mutableListOf<String?>()
        val writer = StepsWriter(sink, store, zone, warnings::add)

        val seg1 = segment(0, 40L)
        val seg2 = segment(1, 60L)

        writer.submit(seg1)
        assertEquals("步數未寫入：未授權 Health Connect", warnings.last())
        assertEquals(0L, store.progress.value.steps)

        writer.submit(seg2)
        assertEquals(2, sink.received.size)
        assertEquals(listOf(seg1, seg2), sink.received.last())
        assertEquals(100L, store.progress.value.steps)
        assertNull(warnings.last())
    }

    @Test
    fun nonSecurityFailure_warnsUnavailable() = runTest {
        val sink = FakeStepsSink(failures = ArrayDeque(listOf(IllegalStateException("HC down"))))
        val store = DailyStepsStore(InMemoryStorage()) { today }
        val warnings = mutableListOf<String?>()
        val writer = StepsWriter(sink, store, zone, warnings::add)

        writer.submit(segment(0, 50L))

        assertEquals("步數未寫入：Health Connect 無法使用", warnings.last())
        assertEquals(0L, store.progress.value.steps)
    }

    @Test
    fun queueCappedAt30() = runTest {
        val sink = FakeStepsSink(alwaysFailWith = IllegalStateException("unavailable"))
        val store = DailyStepsStore(InMemoryStorage()) { today }
        val writer = StepsWriter(sink, store, zone, {})

        val segments = (1..35).map { idx -> segment(idx, idx.toLong()) }
        segments.forEach { writer.submit(it) }

        val lastBatch = sink.received.last()
        assertEquals(30, lastBatch.size)
        assertEquals(segments[5], lastBatch.first())
        assertEquals(segments[34], lastBatch.last())
    }

    @Test
    fun concurrentSubmits_serialized() = runTest {
        val sink = FakeStepsSink(delayMillis = 10L)
        val store = DailyStepsStore(InMemoryStorage()) { today }
        val writer = StepsWriter(sink, store, zone, {})

        val jobs = listOf(
            launch { writer.submit(segment(0, 30L)) },
            launch { writer.submit(segment(1, 45L)) },
        )
        jobs.joinAll()

        assertEquals(1, sink.maxInFlight)
        assertEquals(2, sink.received.size)
        assertEquals(75L, store.progress.value.steps)
    }
}
