package com.walkapp.auto

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

enum class AutoEvent {
    TRIGGERED,
    REJECTED,
    STARTED,
    ARRIVED,
    STOPPED,
    ERROR,
    STEPS_WARNING,
}

class AutoWalkLog(
    private val file: File,
    private val now: () -> ZonedDateTime = { ZonedDateTime.now() },
    private val maxLines: Int = 500,
    private val maxAgeDays: Long = 30,
) {
    @Synchronized
    fun append(run: String, event: AutoEvent, fields: Map<String, Any?> = emptyMap()) {
        val current = now().withNano(0)
        val cutoff = current.minusDays(maxAgeDays).toInstant()

        val kept = mutableListOf<String>()
        if (file.exists()) {
            for (line in file.readLines(Charsets.UTF_8)) {
                val timestamp = parseTimestamp(line) ?: continue
                if (!timestamp.isBefore(cutoff)) {
                    kept.add(line)
                }
            }
        }

        val newLine = buildJsonObject {
            put("t", current.format(DateTimeFormatter.ISO_OFFSET_DATE_TIME))
            put("run", run)
            put("event", event.name)
            for ((key, value) in fields) {
                when (value) {
                    null -> put(key, JsonNull)
                    is String -> put(key, value)
                    is Number -> put(key, value)
                    is Boolean -> put(key, value)
                    else -> put(key, value.toString())
                }
            }
        }.toString()
        kept.add(newLine)

        val trimmed = if (maxLines <= 0) emptyList() else kept.takeLast(maxLines)

        val parent = file.parentFile
        parent?.mkdirs()
        val tmp = if (parent != null) File(parent, "${file.name}.tmp") else File("${file.name}.tmp")
        val content = if (trimmed.isEmpty()) "" else trimmed.joinToString(separator = "\n", postfix = "\n")
        tmp.writeText(content, Charsets.UTF_8)
        if (!tmp.renameTo(file)) {
            Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
    }

    @Synchronized
    fun readLines(): List<String> {
        if (!file.exists()) return emptyList()
        return file.readLines(Charsets.UTF_8).filter { it.isNotEmpty() }
    }

    private fun parseTimestamp(line: String): Instant? {
        if (line.isBlank()) return null
        return try {
            val obj = Json.parseToJsonElement(line) as? JsonObject ?: return null
            val tElem = obj["t"] as? JsonPrimitive ?: return null
            if (!tElem.isString) return null
            OffsetDateTime.parse(tElem.content, DateTimeFormatter.ISO_OFFSET_DATE_TIME).toInstant()
        } catch (_: Exception) {
            null
        }
    }
}
