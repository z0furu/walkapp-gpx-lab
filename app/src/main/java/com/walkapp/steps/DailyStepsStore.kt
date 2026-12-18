package com.walkapp.steps

import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.LocalDate
import java.time.format.DateTimeFormatter

interface KeyValueStorage {
    fun getString(key: String): String?
    fun getLong(key: String, default: Long): Long
    fun putString(key: String, value: String)
    fun putLong(key: String, value: Long)
}

class SharedPrefsStorage(
    private val prefs: SharedPreferences,
) : KeyValueStorage {
    override fun getString(key: String): String? = prefs.getString(key, null)

    override fun getLong(key: String, default: Long): Long = prefs.getLong(key, default)

    override fun putString(key: String, value: String) {
        prefs.edit().putString(key, value).apply()
    }

    override fun putLong(key: String, value: Long) {
        prefs.edit().putLong(key, value).apply()
    }
}

data class DailyProgress(
    val steps: Long,
    val goal: Long,
)

class DailyStepsStore(
    private val storage: KeyValueStorage,
    private val today: () -> LocalDate = { LocalDate.now() },
) {
    private val _progress = MutableStateFlow(loadInitialProgress())
    val progress: StateFlow<DailyProgress> = _progress.asStateFlow()

    @Synchronized
    fun add(steps: Long, date: LocalDate) {
        if (steps <= 0L) return
        if (date != today()) return

        val updatedSteps = storedStepsFor(date) + steps
        storage.putString(KEY_STEPS_DATE, formatDate(date))
        storage.putLong(KEY_STEPS_COUNT, updatedSteps)
        _progress.value = _progress.value.copy(steps = updatedSteps)
    }

    @Synchronized
    fun setGoal(goal: Long) {
        val clamped = goal.coerceIn(MIN_GOAL, MAX_GOAL)
        storage.putLong(KEY_STEPS_GOAL, clamped)
        _progress.value = _progress.value.copy(goal = clamped)
    }

    @Synchronized
    fun refresh() {
        _progress.value = _progress.value.copy(steps = storedStepsFor(today()))
    }

    private fun loadInitialProgress(): DailyProgress {
        val goal = storage.getLong(KEY_STEPS_GOAL, DEFAULT_GOAL).coerceIn(MIN_GOAL, MAX_GOAL)
        return DailyProgress(steps = storedStepsFor(today()), goal = goal)
    }

    private fun storedStepsFor(date: LocalDate): Long =
        if (storage.getString(KEY_STEPS_DATE) == formatDate(date)) {
            storage.getLong(KEY_STEPS_COUNT, 0L).coerceAtLeast(0L)
        } else {
            0L
        }

    private fun formatDate(date: LocalDate): String = date.format(DateTimeFormatter.ISO_LOCAL_DATE)

    companion object {
        const val KEY_STEPS_DATE = "steps_date"
        const val KEY_STEPS_COUNT = "steps_count"
        const val KEY_STEPS_GOAL = "steps_goal"

        const val DEFAULT_GOAL = 9_000L
        const val MIN_GOAL = 1_000L
        const val MAX_GOAL = 30_000L
    }
}
