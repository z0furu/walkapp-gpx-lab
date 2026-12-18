package org.routelab.manual.steps

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneOffset
import kotlin.random.Random

class StepAccumulatorTest {

    private val baseTimeMillis = Instant.parse("2026-01-01T12:00:00Z").toEpochMilli()

    private fun walk(
        accumulator: StepAccumulator,
        startMillis: Long,
        seconds: Int,
        metersPerSec: Double,
    ): List<StepSegment> {
        val segments = mutableListOf<StepSegment>()
        for (i in 1..seconds) {
            accumulator.onTick(
                nowMillis = startMillis + i * 1_000L,
                movedMeters = metersPerSec,
                dtSec = 1.0,
            )?.let(segments::add)
        }
        accumulator.flush()?.let(segments::add)
        return segments
    }

    @Test
    fun oneKm_stepsWithinStrideRange() {
        val acc = StepAccumulator(Random(42), ZoneOffset.UTC)
        val segments = walk(acc, baseTimeMillis, seconds = 1112, metersPerSec = 0.9)
        val totalSteps = segments.sumOf { it.steps }
        val minSteps = (1000.0 / 0.80).toLong()
        val maxSteps = (1000.0 / 0.60).toLong()
        assertTrue(
            "expected totalSteps in $minSteps..$maxSteps, got $totalSteps",
            totalSteps in minSteps..maxSteps,
        )
    }

    @Test
    fun noMovement_noSteps() {
        val acc = StepAccumulator(Random(42), ZoneOffset.UTC)
        for (i in 1..60) {
            assertNull(acc.onTick(baseTimeMillis + i * 1_000L, movedMeters = 0.0, dtSec = 1.0))
        }
        assertNull(acc.flush())
    }

    @Test
    fun segmentsEvery60s() {
        val acc = StepAccumulator(Random(42), ZoneOffset.UTC)
        val segments = walk(acc, baseTimeMillis, seconds = 180, metersPerSec = 0.9)
        assertEquals(3, segments.size)
        for (seg in segments) {
            assertTrue("startMillis < endMillis violated: $seg", seg.startMillis < seg.endMillis)
            assertTrue(
                "duration > 60_000ms: ${seg.endMillis - seg.startMillis}",
                seg.endMillis - seg.startMillis <= 60_000L,
            )
            assertTrue("steps should be positive: $seg", seg.steps > 0)
        }
    }

    @Test
    fun segmentsDoNotOverlap() {
        val acc = StepAccumulator(Random(42), ZoneOffset.UTC)
        val segments = walk(acc, baseTimeMillis, seconds = 180, metersPerSec = 0.9)
        assertTrue("expected multiple segments, got ${segments.size}", segments.size >= 2)
        for (i in 0 until segments.size - 1) {
            val prev = segments[i]
            val next = segments[i + 1]
            assertTrue(
                "segments overlap: prev=$prev, next=$next",
                prev.endMillis <= next.startMillis,
            )
        }
    }

    @Test
    fun splitsAtMidnight() {
        val acc = StepAccumulator(Random(42), ZoneOffset.UTC)
        val start = Instant.parse("2026-01-01T23:59:30Z").toEpochMilli()
        val midnight = Instant.parse("2026-01-02T00:00:00Z").toEpochMilli()

        val segments = walk(acc, start, seconds = 60, metersPerSec = 0.9)
        assertEquals("expected 2 segments across midnight, got $segments", 2, segments.size)
        assertTrue(
            "first segment endMillis (${segments[0].endMillis}) > midnight ($midnight)",
            segments[0].endMillis <= midnight,
        )
        assertTrue(
            "second segment startMillis (${segments[1].startMillis}) < midnight ($midnight)",
            segments[1].startMillis >= midnight,
        )
        for (seg in segments) {
            assertTrue("startMillis < endMillis violated: $seg", seg.startMillis < seg.endMillis)
            assertTrue("steps should be positive: $seg", seg.steps > 0)
        }
    }

    @Test
    fun fractionCarries() {
        val acc = StepAccumulator(Random(42), ZoneOffset.UTC)
        val segments = walk(acc, baseTimeMillis, seconds = 60, metersPerSec = 0.3)
        val totalSteps = segments.sumOf { it.steps }
        assertTrue("expected totalSteps >= 1, got $totalSteps", totalSteps >= 1)
    }

    @Test
    fun maxCadence_atTopSpeed() {
        val acc = StepAccumulator(Random(42), ZoneOffset.UTC)
        val segments = walk(acc, baseTimeMillis, seconds = 60, metersPerSec = 1.725)
        assertTrue("expected at least one segment", segments.isNotEmpty())
        for (seg in segments) {
            assertTrue("segment exceeded 140 steps: $seg", seg.steps <= 140)
        }
    }

    @Test
    fun injectedStride_stepsMatchFormula() {
        val acc = StepAccumulator(Random(42), ZoneOffset.UTC, baseStride = 0.70)
        val segments = walk(acc, baseTimeMillis, seconds = 1000, metersPerSec = 0.9)
        val totalSteps = segments.sumOf { it.steps }
        val expected = 900.0 / 0.70
        val minSteps = (expected * 0.97).toLong()
        val maxSteps = (expected * 1.03).toLong()
        assertTrue(
            "expected totalSteps in $minSteps..$maxSteps, got $totalSteps",
            totalSteps in minSteps..maxSteps,
        )
    }

    @Test
    fun totalSteps_accumulatesAcrossFlush() {
        val acc = StepAccumulator(Random(42), ZoneOffset.UTC)
        val first = walk(acc, baseTimeMillis, seconds = 120, metersPerSec = 0.9)
        val second = walk(acc, baseTimeMillis + 120_000L, seconds = 60, metersPerSec = 0.9)
        val allSegments = first + second
        assertTrue("expected steps in first walk", first.sumOf { it.steps } > 0)
        assertTrue("expected steps in second walk", second.sumOf { it.steps } > 0)
        assertEquals(allSegments.sumOf { it.steps }, acc.totalSteps)
    }
}
