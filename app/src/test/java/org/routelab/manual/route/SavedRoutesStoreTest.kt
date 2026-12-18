package org.routelab.manual.route

import org.routelab.manual.geo.LatLng
import org.routelab.manual.steps.KeyValueStorage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SavedRoutesStoreTest {

    private class InMemoryStorage : KeyValueStorage {
        val strings = HashMap<String, String>()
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

    private val a = LatLng(25.0330, 121.5654)
    private val b = LatLng(25.0340, 121.5654)
    private val c = LatLng(25.0350, 121.5660)

    @Test
    fun addThenNewInstance_roundTrips() {
        val storage = InMemoryStorage()
        val store = SavedRoutesStore(storage, nowMillis = { 42L })
        val result = store.add("  河堤  ", listOf(a, c), listOf(a, b, c))
        assertTrue(result is SaveRouteResult.Saved)

        val loaded = SavedRoutesStore(storage).routes.value.single()
        assertEquals("河堤", loaded.name)
        assertEquals(listOf(a, c), loaded.waypoints)
        assertEquals(listOf(a, b, c), loaded.route.points)
        assertEquals(42L, loaded.savedAtMillis)
        assertEquals(1L, loaded.id)
    }

    @Test
    fun blankName_usesLength_andLongNameIsCut() {
        val store = SavedRoutesStore(InMemoryStorage())
        val blank = (store.add(" ", listOf(a, b), listOf(a, b)) as SaveRouteResult.Saved).route
        assertEquals(SavedRoutesStore.defaultName(blank.route.totalLength), blank.name)
        assertTrue(blank.name.startsWith("路線 0.1"))

        val long = (store.add("x".repeat(50), listOf(a, b), listOf(a, b)) as SaveRouteResult.Saved).route
        assertEquals(SavedRoutesStore.MAX_NAME, long.name.length)
    }

    @Test
    fun newestFirst_removeAndFull() {
        val store = SavedRoutesStore(InMemoryStorage())
        repeat(SavedRoutesStore.MAX) { i -> store.add("r$i", listOf(a, b), listOf(a, b)) }
        assertEquals("r${SavedRoutesStore.MAX - 1}", store.routes.value.first().name)
        assertEquals(SaveRouteResult.Full, store.add("more", listOf(a, b), listOf(a, b)))

        val firstId = store.routes.value.last().id
        store.remove(firstId)
        assertEquals(SavedRoutesStore.MAX - 1, store.routes.value.size)
        assertTrue(store.routes.value.none { it.id == firstId })
        assertTrue(store.add("more", listOf(a, b), listOf(a, b)) is SaveRouteResult.Saved)
    }

    @Test
    fun corruptStorage_loadsEmpty() {
        val storage = InMemoryStorage()
        storage.strings[SavedRoutesStore.KEY] = "{not json"
        assertTrue(SavedRoutesStore(storage).routes.value.isEmpty())
    }
}
