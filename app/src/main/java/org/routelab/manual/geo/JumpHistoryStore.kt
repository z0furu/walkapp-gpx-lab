package org.routelab.manual.geo

import org.routelab.manual.steps.KeyValueStorage
import org.routelab.manual.steps.readJson
import org.routelab.manual.steps.writeJson
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable

data class JumpHistoryEntry(
    val point: LatLng,
    val atMillis: Long,
)

class JumpHistoryStore(
    private val storage: KeyValueStorage,
    private val nowMillis: () -> Long = System::currentTimeMillis,
) {
    private val _entries = MutableStateFlow(load())
    val entries: StateFlow<List<JumpHistoryEntry>> = _entries.asStateFlow()

    @Synchronized
    fun record(point: LatLng) {
        val deduplicated = _entries.value.filterNot {
            GeoMath.distance(it.point, point) < DUPLICATE_METERS
        }
        val entry = JumpHistoryEntry(
            point = point,
            atMillis = nowMillis(),
        )
        val updated = (listOf(entry) + deduplicated).take(MAX)
        persist(updated)
        _entries.value = updated
    }

    @Synchronized
    fun clear() {
        persist(emptyList())
        _entries.value = emptyList()
    }

    private fun load(): List<JumpHistoryEntry> {
        val dtos = storage.readJson<List<EntryDto>>(KEY) ?: return emptyList()
        return dtos.map { dto ->
            JumpHistoryEntry(
                point = LatLng(dto.lat, dto.lon),
                atMillis = dto.at,
            )
        }
    }

    private fun persist(list: List<JumpHistoryEntry>) {
        val dtos = list.map { entry ->
            EntryDto(
                lat = entry.point.lat,
                lon = entry.point.lon,
                at = entry.atMillis,
            )
        }
        storage.writeJson(KEY, dtos)
    }

    @Serializable
    private data class EntryDto(
        val lat: Double,
        val lon: Double,
        val at: Long,
    )

    companion object {
        const val KEY = "jump_history"
        const val MAX = 20
        const val DUPLICATE_METERS = 5.0
    }
}
