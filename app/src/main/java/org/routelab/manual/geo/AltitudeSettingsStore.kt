package org.routelab.manual.geo

import org.routelab.manual.steps.KeyValueStorage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class AltitudeSettingsStore(
    private val storage: KeyValueStorage,
) {
    private val _baseMeters = MutableStateFlow(load())
    val baseMeters: StateFlow<Double> = _baseMeters.asStateFlow()

    @Synchronized
    fun set(meters: Double): Boolean {
        if (!isValid(meters)) return false
        storage.putString(KEY, meters.toString())
        _baseMeters.value = meters
        return true
    }

    @Synchronized
    fun reset() {
        storage.putString(KEY, DEFAULT_METERS.toString())
        _baseMeters.value = DEFAULT_METERS
    }

    private fun load(): Double {
        val parsed = storage.getString(KEY)?.toDoubleOrNull() ?: return DEFAULT_METERS
        return if (isValid(parsed)) parsed else DEFAULT_METERS
    }

    private fun isValid(meters: Double): Boolean =
        meters.isFinite() && meters in MIN_METERS..MAX_METERS

    companion object {
        const val KEY = "base_altitude_m"
        const val DEFAULT_METERS = 20.0
        const val MIN_METERS = -100.0
        const val MAX_METERS = 9000.0
    }
}
