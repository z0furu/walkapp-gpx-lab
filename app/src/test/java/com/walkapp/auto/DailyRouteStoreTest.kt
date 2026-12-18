package com.walkapp.auto

import com.walkapp.geo.LatLng
import com.walkapp.steps.KeyValueStorage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class DailyRouteStoreTest {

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
    fun saveThenLoad_withNewInstance_roundTrips() {
        val storage = InMemoryStorage()
        val fixedNow = 1_764_400_000_000L
        val waypoints = listOf(
            LatLng(-0.0688, 0.0093),
            LatLng(-0.0650, 0.0150),
            LatLng(-0.0600, 0.0200),
        )
        val routePoints = listOf(
            LatLng(-0.0688, 0.0093),
            LatLng(-0.0670, 0.0120),
            LatLng(-0.0650, 0.0150),
            LatLng(-0.0625, 0.0175),
            LatLng(-0.0600, 0.0200),
        )

        val writer = DailyRouteStore(storage, nowMillis = { fixedNow })
        writer.save(waypoints, routePoints)

        val reader = DailyRouteStore(storage)
        val loaded = reader.load()
        assertNotNull(loaded)
        loaded!!

        assertEquals(fixedNow, loaded.savedAtMillis)
        assertEquals(waypoints.size, loaded.waypoints.size)
        waypoints.zip(loaded.waypoints).forEach { (expected, actual) ->
            assertEquals(expected.lat, actual.lat, 1e-6)
            assertEquals(expected.lon, actual.lon, 1e-6)
        }
        assertEquals(routePoints.size, loaded.route.points.size)
        routePoints.zip(loaded.route.points).forEach { (expected, actual) ->
            assertEquals(expected.lat, actual.lat, 1e-6)
            assertEquals(expected.lon, actual.lon, 1e-6)
        }

        assertNotNull(reader.saved.value)
        assertEquals(fixedNow, reader.saved.value!!.savedAtMillis)
    }

    @Test
    fun emptyStorage_loadsNull() {
        val storage = InMemoryStorage()
        val store = DailyRouteStore(storage)

        assertNull(store.load())
        assertNull(store.saved.value)
    }

    @Test
    fun corruptOrTooShort_loadsNull() {
        val storage = InMemoryStorage()
        val store = DailyRouteStore(storage)

        storage.putString(DailyRouteStore.KEY_ROUTE, "garbage")
        assertNull(store.load())

        storage.putString(DailyRouteStore.KEY_ROUTE, "")
        assertNull(store.load())

        storage.putString(
            DailyRouteStore.KEY_ROUTE,
            """{"waypoints":[{"lat":0.0330,"lon":0.0654}],"routePoints":[{"lat":0.0330,"lon":0.0654}],"savedAtMillis":1000}""",
        )
        assertNull(store.load())
    }

    @Test
    fun save_overwritesPrevious() {
        val storage = InMemoryStorage()
        var now = 1_000L
        val store = DailyRouteStore(storage, nowMillis = { now })

        val waypointsA = listOf(LatLng(0.0330, 0.0654), LatLng(0.0340, 0.0664))
        val routeA = listOf(LatLng(0.0330, 0.0654), LatLng(0.0335, 0.0659), LatLng(0.0340, 0.0664))
        store.save(waypointsA, routeA)

        now = 2_000L
        val waypointsB = listOf(LatLng(-0.0688, 0.0093), LatLng(-0.0600, 0.0200))
        val routeB = listOf(LatLng(-0.0688, 0.0093), LatLng(-0.0600, 0.0200))
        store.save(waypointsB, routeB)

        val loaded = store.load()
        assertNotNull(loaded)
        loaded!!
        assertEquals(2_000L, loaded.savedAtMillis)
        assertEquals(waypointsB, loaded.waypoints)
        assertEquals(routeB, loaded.route.points)
    }

    @Test
    fun clear_removesRoute() {
        val storage = InMemoryStorage()
        val store = DailyRouteStore(storage, nowMillis = { 1_000L })

        store.save(
            waypoints = listOf(LatLng(0.0330, 0.0654), LatLng(0.0340, 0.0664)),
            routePoints = listOf(LatLng(0.0330, 0.0654), LatLng(0.0340, 0.0664)),
        )
        assertNotNull(store.load())
        assertNotNull(store.saved.value)

        store.clear()

        assertNull(store.load())
        assertNull(store.saved.value)
    }

    @Test
    fun save_updatesSavedFlow() {
        val storage = InMemoryStorage()
        val store = DailyRouteStore(storage, nowMillis = { 5_000L })
        assertNull(store.saved.value)

        val waypoints = listOf(LatLng(0.0330, 0.0654), LatLng(0.0340, 0.0664))
        val routePoints = listOf(LatLng(0.0330, 0.0654), LatLng(0.0340, 0.0664))
        store.save(waypoints, routePoints)

        val current = store.saved.value
        assertNotNull(current)
        assertEquals(5_000L, current!!.savedAtMillis)
        assertEquals(waypoints, current.waypoints)
        assertEquals(routePoints, current.route.points)
    }

    @Test
    fun save_rejectsFewerThanTwoRoutePoints() {
        val storage = InMemoryStorage()
        val store = DailyRouteStore(storage)

        assertThrows(IllegalArgumentException::class.java) {
            store.save(
                waypoints = listOf(LatLng(0.0330, 0.0654)),
                routePoints = listOf(LatLng(0.0330, 0.0654)),
            )
        }
    }
}
