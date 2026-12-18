package org.routelab.manual.geo

import org.routelab.manual.steps.KeyValueStorage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class JumpHistoryStoreTest {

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
    fun record_thenNewInstance_roundTrips() {
        val storage = InMemoryStorage()
        var t = 1000L
        val point = LatLng(25.033, 121.5654)

        val writer = JumpHistoryStore(storage, nowMillis = { t })
        writer.record(point)

        val reader = JumpHistoryStore(storage)
        val loaded = reader.entries.value
        assertEquals(1, loaded.size)
        val entry = loaded.single()
        assertEquals(point.lat, entry.point.lat, 1e-6)
        assertEquals(point.lon, entry.point.lon, 1e-6)
        assertEquals(1000L, entry.atMillis)
    }

    @Test
    fun newestFirst() {
        val storage = InMemoryStorage()
        var t = 1L
        val store = JumpHistoryStore(storage, nowMillis = { t })
        val pointA = LatLng(25.033, 121.5654)
        val pointB = LatLng(25.050, 121.5654)

        store.record(pointA)
        t = 2L
        store.record(pointB)

        assertEquals(
            listOf(
                JumpHistoryEntry(pointB, 2L),
                JumpHistoryEntry(pointA, 1L),
            ),
            store.entries.value,
        )
    }

    @Test
    fun nearDuplicate_movesToFrontWithNewTime() {
        val storage = InMemoryStorage()
        var t = 1L
        val store = JumpHistoryStore(storage, nowMillis = { t })
        val pointA = LatLng(25.033, 121.5654)
        val pointB = LatLng(25.050, 121.5654)
        val pointAPrime = LatLng(pointA.lat + 0.00001, pointA.lon)

        store.record(pointA)
        t = 2L
        store.record(pointB)
        t = 3L
        store.record(pointAPrime)

        val entries = store.entries.value
        assertEquals(2, entries.size)
        assertEquals(pointAPrime, entries[0].point)
        assertEquals(3L, entries[0].atMillis)
        assertEquals(JumpHistoryEntry(pointB, 2L), entries[1])
    }

    @Test
    fun sixMetersApart_keepsBoth() {
        val storage = InMemoryStorage()
        var t = 1L
        val store = JumpHistoryStore(storage, nowMillis = { t })
        val pointA = LatLng(25.033, 121.5654)
        val pointB = LatLng(pointA.lat + 0.000054, pointA.lon)

        store.record(pointA)
        t = 2L
        store.record(pointB)

        assertEquals(2, store.entries.value.size)
    }

    @Test
    fun justUnderFiveMeters_merges() {
        val storage = InMemoryStorage()
        var t = 1L
        val store = JumpHistoryStore(storage, nowMillis = { t })
        val pointA = LatLng(25.033, 121.5654)
        val pointB = GeoMath.offset(pointA, 0.0, 4.9)

        store.record(pointA)
        t = 2L
        store.record(pointB)

        assertEquals(1, store.entries.value.size)
        assertEquals(JumpHistoryEntry(pointB, 2L), store.entries.value.single())
    }

    @Test
    fun justOverFiveMeters_keepsBoth() {
        val storage = InMemoryStorage()
        var t = 1L
        val store = JumpHistoryStore(storage, nowMillis = { t })
        val pointA = LatLng(25.033, 121.5654)
        val pointB = GeoMath.offset(pointA, 0.0, 5.1)

        store.record(pointA)
        t = 2L
        store.record(pointB)

        assertEquals(2, store.entries.value.size)
    }

    @Test
    fun overMax_dropsOldest() {
        val storage = InMemoryStorage()
        var t = 0L
        val store = JumpHistoryStore(storage, nowMillis = { t })

        for (i in 0 until 21) {
            t = i.toLong()
            store.record(LatLng(25.0 + i * 0.01, 121.5654))
        }

        val entries = store.entries.value
        assertEquals(JumpHistoryStore.MAX, entries.size)
        val expectedOldest = LatLng(25.0 + 1 * 0.01, 121.5654)
        val dropped = LatLng(25.0, 121.5654)
        assertEquals(expectedOldest, entries.last().point)
        assertFalse(entries.any { it.point == dropped })
    }

    @Test
    fun clear_emptiesAndPersists() {
        val storage = InMemoryStorage()
        var t = 1L
        val store = JumpHistoryStore(storage, nowMillis = { t })
        store.record(LatLng(25.033, 121.5654))
        t = 2L
        store.record(LatLng(25.050, 121.5654))

        store.clear()

        assertTrue(store.entries.value.isEmpty())
        val reloaded = JumpHistoryStore(storage)
        assertTrue(reloaded.entries.value.isEmpty())
    }

    @Test
    fun corruptJson_returnsEmpty() {
        val storage = InMemoryStorage()
        storage.putString(JumpHistoryStore.KEY, "not json")
        var t = 100L

        val store = JumpHistoryStore(storage, nowMillis = { t })
        assertTrue(store.entries.value.isEmpty())

        val point = LatLng(25.033, 121.5654)
        store.record(point)
        assertEquals(listOf(JumpHistoryEntry(point, 100L)), store.entries.value)
        val reloaded = JumpHistoryStore(storage)
        assertEquals(listOf(JumpHistoryEntry(point, 100L)), reloaded.entries.value)
    }
}
