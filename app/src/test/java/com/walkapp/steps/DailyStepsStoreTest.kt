package com.walkapp.steps

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class DailyStepsStoreTest {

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

    @Test
    fun defaultGoalIs9000() {
        val storage = InMemoryStorage()
        val store = DailyStepsStore(storage) { LocalDate.of(2026, 11, 28) }

        assertEquals(DailyProgress(steps = 0L, goal = 9000L), store.progress.value)
    }

    @Test
    fun sameDay_accumulates() {
        val storage = InMemoryStorage()
        val day = LocalDate.of(2026, 11, 28)
        val store = DailyStepsStore(storage) { day }

        store.add(100L, day)
        store.add(50L, day)

        assertEquals(DailyProgress(steps = 150L, goal = 9000L), store.progress.value)
    }

    @Test
    fun newDay_resetsToZero() {
        val storage = InMemoryStorage()
        var currentDay = LocalDate.of(2026, 11, 28)
        val store = DailyStepsStore(storage) { currentDay }

        store.add(100L, currentDay)
        assertEquals(100L, store.progress.value.steps)

        currentDay = currentDay.plusDays(1)
        store.refresh()
        assertEquals(0L, store.progress.value.steps)

        store.add(30L, currentDay)
        assertEquals(30L, store.progress.value.steps)
    }

    @Test
    fun persistsAcrossInstances() {
        val storage = InMemoryStorage()
        val day = LocalDate.of(2026, 11, 28)
        val first = DailyStepsStore(storage) { day }
        first.setGoal(12_000L)
        first.add(450L, day)

        val second = DailyStepsStore(storage) { day }
        assertEquals(DailyProgress(steps = 450L, goal = 12_000L), second.progress.value)
    }

    @Test
    fun goalClamped() {
        val storage = InMemoryStorage()
        val store = DailyStepsStore(storage) { LocalDate.of(2026, 11, 28) }

        store.setGoal(500L)
        assertEquals(1000L, store.progress.value.goal)

        store.setGoal(50_000L)
        assertEquals(30_000L, store.progress.value.goal)
    }

    @Test
    fun addForOtherDate_doesNotAffectTodayProgress() {
        val storage = InMemoryStorage()
        val today = LocalDate.of(2026, 11, 28)
        val yesterday = today.minusDays(1)
        val store = DailyStepsStore(storage) { today }

        store.add(100L, today)
        store.add(250L, yesterday)

        assertEquals(100L, store.progress.value.steps)
    }

    @Test
    fun newDay_addWithoutRefresh_startsFromZero() {
        val storage = InMemoryStorage()
        var currentDay = LocalDate.of(2026, 11, 28)
        val store = DailyStepsStore(storage) { currentDay }

        store.add(100L, currentDay)
        currentDay = currentDay.plusDays(1)
        store.add(40L, currentDay)

        assertEquals(40L, store.progress.value.steps)
    }
}
