package com.walkapp.auto

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.time.ZoneId
import java.time.ZonedDateTime

class AutoWalkLogTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val taipei = ZoneId.of("Asia/Taipei")

    @Test
    fun append_writesOneJsonObjectPerLine() {
        val file = File(tempFolder.root, "auto-walk.jsonl")
        val fixedNow = ZonedDateTime.of(2020, 1, 5, 10, 15, 2, 123_456_789, taipei)
        val log = AutoWalkLog(file, now = { fixedNow })

        log.append(
            run = "r1",
            event = AutoEvent.TRIGGERED,
            fields = mapOf("steps" to 3000, "minutes" to 30),
        )
        log.append(
            run = "r2",
            event = AutoEvent.STARTED,
            fields = mapOf("ok" to true, "note" to null),
        )

        val lines = log.readLines()
        assertEquals(2, lines.size)

        val first = Json.parseToJsonElement(lines[0]).jsonObject
        assertEquals("2020-01-05T10:15:02+08:00", first["t"]!!.jsonPrimitive.content)
        assertEquals("r1", first["run"]!!.jsonPrimitive.content)
        assertEquals("TRIGGERED", first["event"]!!.jsonPrimitive.content)

        val steps = first["steps"]!!.jsonPrimitive
        assertFalse("steps should be a JSON number, not a string", steps.isString)
        assertEquals(3000, steps.int)

        val minutes = first["minutes"]!!.jsonPrimitive
        assertFalse("minutes should be a JSON number, not a string", minutes.isString)
        assertEquals(30, minutes.int)

        val second = Json.parseToJsonElement(lines[1]).jsonObject
        val ok = second["ok"]!!.jsonPrimitive
        assertFalse("ok should be a JSON boolean, not a string", ok.isString)
        assertTrue(ok.boolean)
        assertEquals(JsonNull, second["note"])
    }

    @Test
    fun append_escapesStrings() {
        val file = File(tempFolder.root, "auto-walk.jsonl")
        val fixedNow = ZonedDateTime.of(2020, 1, 5, 10, 15, 2, 0, taipei)
        val log = AutoWalkLog(file, now = { fixedNow })

        val rawReason = "a\"b\nc"
        log.append(
            run = "r1",
            event = AutoEvent.REJECTED,
            fields = mapOf("reason" to rawReason),
        )

        val lines = log.readLines()
        assertEquals(1, lines.size)

        val obj = Json.parseToJsonElement(lines[0]).jsonObject
        assertEquals(rawReason, obj["reason"]!!.jsonPrimitive.content)
    }

    @Test
    fun append_keepsAtMostMaxLines() {
        val file = File(tempFolder.root, "auto-walk.jsonl")
        val fixedNow = ZonedDateTime.of(2020, 1, 5, 10, 15, 2, 0, taipei)
        val log = AutoWalkLog(file, now = { fixedNow }, maxLines = 5)

        for (i in 1..8) {
            log.append(run = "r$i", event = AutoEvent.STARTED)
        }

        val lines = log.readLines()
        assertEquals(5, lines.size)

        val runs = lines.map { Json.parseToJsonElement(it).jsonObject["run"]!!.jsonPrimitive.content }
        assertEquals(listOf("r4", "r5", "r6", "r7", "r8"), runs)
    }

    @Test
    fun append_dropsEntriesOlderThanMaxAge() {
        val file = File(tempFolder.root, "auto-walk.jsonl")
        val nowTime = ZonedDateTime.of(2020, 1, 5, 10, 15, 2, 0, taipei)
        var currentTime = nowTime.minusDays(40)
        val log = AutoWalkLog(file, now = { currentTime }, maxAgeDays = 30)

        log.append(run = "old", event = AutoEvent.ARRIVED)

        currentTime = nowTime
        log.append(run = "recent", event = AutoEvent.STARTED)

        val lines = log.readLines()
        assertEquals(1, lines.size)

        val obj = Json.parseToJsonElement(lines[0]).jsonObject
        assertEquals("recent", obj["run"]!!.jsonPrimitive.content)
    }

    @Test
    fun append_ignoresUnparseableOldLines() {
        val file = File(tempFolder.root, "auto-walk.jsonl")
        file.writeText("not json\n", Charsets.UTF_8)

        val fixedNow = ZonedDateTime.of(2020, 1, 5, 10, 15, 2, 0, taipei)
        val log = AutoWalkLog(file, now = { fixedNow })

        log.append(run = "r1", event = AutoEvent.TRIGGERED)

        val lines = log.readLines()
        assertEquals(1, lines.size)

        val obj = Json.parseToJsonElement(lines[0]).jsonObject
        assertEquals("r1", obj["run"]!!.jsonPrimitive.content)
    }

    @Test
    fun missingFile_isCreated() {
        val file = File(tempFolder.root, "nested/auto-walk.jsonl")
        assertFalse(file.exists())

        val fixedNow = ZonedDateTime.of(2020, 1, 5, 10, 15, 2, 0, taipei)
        val log = AutoWalkLog(file, now = { fixedNow })

        log.append(run = "r1", event = AutoEvent.TRIGGERED)

        assertTrue(file.exists())
        assertEquals(1, log.readLines().size)
    }
}
