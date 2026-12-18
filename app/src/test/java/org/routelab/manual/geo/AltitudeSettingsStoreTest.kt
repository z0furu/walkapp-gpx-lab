package org.routelab.manual.geo

import org.routelab.manual.steps.KeyValueStorage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AltitudeSettingsStoreTest {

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
    fun default_is20() {
        val store = AltitudeSettingsStore(InMemoryStorage())
        assertEquals(20.0, store.baseMeters.value, 0.0)
    }

    @Test
    fun set_thenNewInstance_roundTrips() {
        val storage = InMemoryStorage()
        val writer = AltitudeSettingsStore(storage)

        assertTrue(writer.set(350.5))
        assertEquals(350.5, writer.baseMeters.value, 0.0)

        val reader = AltitudeSettingsStore(storage)
        assertEquals(350.5, reader.baseMeters.value, 0.0)
    }

    @Test
    fun set_outOfRange_rejected() {
        val store = AltitudeSettingsStore(InMemoryStorage())

        assertFalse(store.set(9000.1))
        assertFalse(store.set(-100.1))
        assertFalse(store.set(Double.NaN))
        assertFalse(store.set(Double.POSITIVE_INFINITY))
        assertEquals(20.0, store.baseMeters.value, 0.0)
    }

    @Test
    fun set_bounds_accepted() {
        val store = AltitudeSettingsStore(InMemoryStorage())

        assertTrue(store.set(-100.0))
        assertEquals(-100.0, store.baseMeters.value, 0.0)

        assertTrue(store.set(9000.0))
        assertEquals(9000.0, store.baseMeters.value, 0.0)
    }

    @Test
    fun corruptValue_fallsBackToDefault() {
        val storage = InMemoryStorage()
        storage.putString(AltitudeSettingsStore.KEY, "abc")

        val store = AltitudeSettingsStore(storage)
        assertEquals(20.0, store.baseMeters.value, 0.0)
    }

    @Test
    fun outOfRangeStored_fallsBackToDefault() {
        val storage = InMemoryStorage()
        storage.putString(AltitudeSettingsStore.KEY, "99999")

        val store = AltitudeSettingsStore(storage)
        assertEquals(20.0, store.baseMeters.value, 0.0)
    }

    @Test
    fun reset_restoresDefaultAndPersists() {
        val storage = InMemoryStorage()
        val writer = AltitudeSettingsStore(storage)
        assertTrue(writer.set(350.0))

        writer.reset()
        assertEquals(20.0, writer.baseMeters.value, 0.0)

        val reader = AltitudeSettingsStore(storage)
        assertEquals(20.0, reader.baseMeters.value, 0.0)
    }
}
