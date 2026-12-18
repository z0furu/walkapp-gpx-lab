package com.walkapp.auto

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.double
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.time.ZoneId
import java.time.ZonedDateTime

class AutoRunReporterTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val taipei = ZoneId.of("Asia/Taipei")
    private val fixedZdt = ZonedDateTime.of(2020, 1, 5, 10, 15, 0, 0, taipei)

    private fun newLog(name: String = "auto-walk.jsonl"): AutoWalkLog =
        AutoWalkLog(File(tempFolder.root, name), now = { fixedZdt })

    private fun parseLines(log: AutoWalkLog): List<JsonObject> =
        log.readLines().map { Json.parseToJsonElement(it).jsonObject }

    @Test
    fun startedThenArrived_logsBothAndEnds() {
        val log = newLog()
        var now = 1_000_000L
        val reporter = AutoRunReporter(log, nowMillis = { now })

        reporter.started("r1", 1234.0, 3000L, 30)
        assertTrue(reporter.active)

        now += 31L * 60_000L
        reporter.arrived(3012L)
        assertFalse(reporter.active)

        val entries = parseLines(log)
        assertEquals(2, entries.size)

        val started = entries[0]
        assertEquals("r1", started["run"]!!.jsonPrimitive.content)
        assertEquals("STARTED", started["event"]!!.jsonPrimitive.content)
        assertEquals(1234.0, started["routeMeters"]!!.jsonPrimitive.double, 1e-6)
        assertEquals(3000L, started["targetSteps"]!!.jsonPrimitive.long)
        assertEquals(30, started["minutes"]!!.jsonPrimitive.int)

        val arrived = entries[1]
        assertEquals("r1", arrived["run"]!!.jsonPrimitive.content)
        assertEquals("ARRIVED", arrived["event"]!!.jsonPrimitive.content)
        assertEquals(3012L, arrived["steps"]!!.jsonPrimitive.long)
        assertEquals(31.0, arrived["elapsedMinutes"]!!.jsonPrimitive.double, 1e-6)
    }

    @Test
    fun arrived_roundsElapsedMinutesToOneDecimal() {
        val log = newLog()
        var now = 1_000_000L
        val reporter = AutoRunReporter(log, nowMillis = { now })

        reporter.started("r1", 1000.0, 3000L, 30)
        now += 31L * 60_000L + 20_000L // 31.333... minutes -> 31.3
        reporter.arrived(3000L)

        val entries = parseLines(log)
        assertEquals(31.3, entries[1]["elapsedMinutes"]!!.jsonPrimitive.double, 1e-6)
    }

    @Test
    fun eventsWithoutActiveRun_areIgnored() {
        val log = newLog()
        val reporter = AutoRunReporter(log, nowMillis = { 1_000L })

        reporter.arrived(100L)
        reporter.stopped(50L)
        reporter.error("MOCK_NOT_ALLOWED")
        reporter.stepsWarning("health connect unavailable")

        assertFalse(reporter.active)
        assertTrue(log.readLines().isEmpty())
    }

    @Test
    fun stepsWarning_doesNotEndRun() {
        val log = newLog()
        val reporter = AutoRunReporter(log, nowMillis = { 1_000L })

        reporter.started("r1", 1000.0, 3000L, 30)
        reporter.stepsWarning("x")

        assertTrue(reporter.active)
        val entries = parseLines(log)
        assertEquals(2, entries.size)
        assertEquals("STEPS_WARNING", entries[1]["event"]!!.jsonPrimitive.content)
        assertEquals("r1", entries[1]["run"]!!.jsonPrimitive.content)
        assertEquals("x", entries[1]["message"]!!.jsonPrimitive.content)
    }

    @Test
    fun error_endsRun() {
        val log = newLog()
        val reporter = AutoRunReporter(log, nowMillis = { 1_000L })

        reporter.started("r1", 1000.0, 3000L, 30)
        reporter.error("MOCK_NOT_ALLOWED")
        assertFalse(reporter.active)

        reporter.arrived(3000L)

        val entries = parseLines(log)
        assertEquals(2, entries.size)
        assertEquals("ERROR", entries[1]["event"]!!.jsonPrimitive.content)
        assertEquals("r1", entries[1]["run"]!!.jsonPrimitive.content)
        assertEquals("MOCK_NOT_ALLOWED", entries[1]["code"]!!.jsonPrimitive.content)
    }

    @Test
    fun startedWhileActive_supersedesPrevious() {
        val log = newLog()
        val reporter = AutoRunReporter(log, nowMillis = { 1_000L })

        reporter.started("r1", 1000.0, 3000L, 30)
        reporter.started("r2", 1500.0, 4000L, 40)

        assertTrue(reporter.active)
        val entries = parseLines(log)
        assertEquals(3, entries.size)

        assertEquals("r1", entries[0]["run"]!!.jsonPrimitive.content)
        assertEquals("STARTED", entries[0]["event"]!!.jsonPrimitive.content)

        assertEquals("r1", entries[1]["run"]!!.jsonPrimitive.content)
        assertEquals("STOPPED", entries[1]["event"]!!.jsonPrimitive.content)
        assertEquals("SUPERSEDED", entries[1]["reason"]!!.jsonPrimitive.content)

        assertEquals("r2", entries[2]["run"]!!.jsonPrimitive.content)
        assertEquals("STARTED", entries[2]["event"]!!.jsonPrimitive.content)
    }

    @Test
    fun triggeredAndRejected_alwaysLogged() {
        val log = newLog()
        val reporter = AutoRunReporter(log, nowMillis = { 1_000L })

        reporter.triggered("r1", 3000L, 30)
        reporter.rejected("r1", "BUSY")

        assertFalse(reporter.active)
        val entries = parseLines(log)
        assertEquals(2, entries.size)

        assertEquals("r1", entries[0]["run"]!!.jsonPrimitive.content)
        assertEquals("TRIGGERED", entries[0]["event"]!!.jsonPrimitive.content)
        assertEquals(3000L, entries[0]["steps"]!!.jsonPrimitive.long)
        assertEquals(30, entries[0]["minutes"]!!.jsonPrimitive.int)

        assertEquals("r1", entries[1]["run"]!!.jsonPrimitive.content)
        assertEquals("REJECTED", entries[1]["event"]!!.jsonPrimitive.content)
        assertEquals("BUSY", entries[1]["reason"]!!.jsonPrimitive.content)
    }

    @Test
    fun stopped_logsStepsAndReasonAndEndsRun() {
        val log = newLog()
        val reporter = AutoRunReporter(log, nowMillis = { 1_000L })

        reporter.started("r1", 1000.0, 3000L, 30)
        reporter.stopped(500L)

        assertFalse(reporter.active)
        val entries = parseLines(log)
        assertEquals(2, entries.size)
        assertEquals("r1", entries[1]["run"]!!.jsonPrimitive.content)
        assertEquals("STOPPED", entries[1]["event"]!!.jsonPrimitive.content)
        assertEquals(500L, entries[1]["steps"]!!.jsonPrimitive.long)
        assertEquals("USER", entries[1]["reason"]!!.jsonPrimitive.content)
    }

    @Test
    fun logFailure_doesNotThrow() {
        val regularFile = tempFolder.newFile("blocking-file")
        val impossibleLogFile = File(regularFile, "auto-walk.jsonl")
        val log = AutoWalkLog(impossibleLogFile, now = { fixedZdt })
        val reporter = AutoRunReporter(log, nowMillis = { 1_000L })

        reporter.triggered("r1", 3000L, 30)
        reporter.rejected("r0", "BUSY")
        assertFalse(reporter.active)

        reporter.started("r1", 1000.0, 3000L, 30)
        assertTrue(reporter.active)

        reporter.stepsWarning("warn")
        assertTrue(reporter.active)

        reporter.arrived(3000L)
        assertFalse(reporter.active)
    }
}
