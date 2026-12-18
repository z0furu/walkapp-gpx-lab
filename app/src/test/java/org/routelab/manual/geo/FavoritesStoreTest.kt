package org.routelab.manual.geo

import org.routelab.manual.steps.KeyValueStorage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FavoritesStoreTest {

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
    fun addThenNewInstance_roundTrips() {
        val storage = InMemoryStorage()
        val fixedNow = 1_764_400_000_000L
        val point = LatLng(25.033, 121.5654)

        val writer = FavoritesStore(storage, nowMillis = { fixedNow })
        val result = writer.add("家", point)
        assertTrue(result is AddResult.Added)

        val reader = FavoritesStore(storage)
        val loaded = reader.favorites.value
        assertEquals(1, loaded.size)
        val fav = loaded.single()
        assertEquals("家", fav.name)
        assertEquals(point.lat, fav.point.lat, 1e-6)
        assertEquals(point.lon, fav.point.lon, 1e-6)
        assertEquals(fixedNow, fav.createdAtMillis)
    }

    @Test
    fun newestFirst() {
        val storage = InMemoryStorage()
        val store = FavoritesStore(storage, nowMillis = { 1_000L })
        val pointA = LatLng(25.0330, 121.5654)
        val pointB = GeoMath.offset(pointA, 90.0, 50.0)

        val resA = store.add("A", pointA) as AddResult.Added
        val resB = store.add("B", pointB) as AddResult.Added

        assertEquals(listOf(resB.favorite, resA.favorite), store.favorites.value)
    }

    @Test
    fun nameTrimmed() {
        val storage = InMemoryStorage()
        val store = FavoritesStore(storage, nowMillis = { 1_000L })

        val result = store.add("  公司  ", LatLng(25.033, 121.5654)) as AddResult.Added

        assertEquals("公司", result.favorite.name)
        assertEquals("公司", store.favorites.value.single().name)
    }

    @Test
    fun blankName_usesDefault() {
        val storage = InMemoryStorage()
        val store = FavoritesStore(storage, nowMillis = { 1_000L })

        val result = store.add("   ", LatLng(25.033, 121.5654)) as AddResult.Added

        assertEquals("25.03300, 121.56540", result.favorite.name)
    }

    @Test
    fun longName_truncatedTo30() {
        val storage = InMemoryStorage()
        val store = FavoritesStore(storage, nowMillis = { 1_000L })
        val longName = "a".repeat(40)

        val result = store.add(longName, LatLng(25.033, 121.5654)) as AddResult.Added

        assertEquals(30, result.favorite.name.length)
        assertEquals("a".repeat(30), result.favorite.name)
    }

    @Test
    fun fullAt50() {
        val storage = InMemoryStorage()
        val store = FavoritesStore(storage, nowMillis = { 1_000L })
        val origin = LatLng(25.033, 121.5654)

        for (i in 0 until FavoritesStore.MAX) {
            val pt = GeoMath.offset(origin, 0.0, i * 150.0)
            val result = store.add("Spot $i", pt)
            assertTrue("Expected Added at index $i", result is AddResult.Added)
        }
        assertEquals(FavoritesStore.MAX, store.favorites.value.size)

        val overflowPoint = GeoMath.offset(origin, 0.0, FavoritesStore.MAX * 150.0)
        val overflowResult = store.add("Overflow", overflowPoint)
        assertEquals(AddResult.Full, overflowResult)
        assertEquals(FavoritesStore.MAX, store.favorites.value.size)
    }

    @Test
    fun duplicateWithin5m() {
        val storage = InMemoryStorage()
        val store = FavoritesStore(storage, nowMillis = { 1_000L })
        val p = LatLng(25.033, 121.5654)

        assertTrue(store.add("Origin", p) is AddResult.Added)
        assertEquals(AddResult.Duplicate, store.add("Near", GeoMath.offset(p, 0.0, 4.9)))
        assertTrue(store.add("FarEnough", GeoMath.offset(p, 0.0, 5.1)) is AddResult.Added)
    }

    @Test
    fun remove_persists() {
        val storage = InMemoryStorage()
        val store = FavoritesStore(storage, nowMillis = { 1_000L })
        val pA = LatLng(25.033, 121.5654)
        val pB = GeoMath.offset(pA, 90.0, 100.0)

        val a = (store.add("A", pA) as AddResult.Added).favorite
        val b = (store.add("B", pB) as AddResult.Added).favorite

        store.remove(a.id)

        assertEquals(listOf(b), store.favorites.value)
        val reloaded = FavoritesStore(storage)
        assertEquals(listOf(b), reloaded.favorites.value)
    }

    @Test
    fun idsStayUniqueAfterRemove() {
        val storage = InMemoryStorage()
        val store = FavoritesStore(storage, nowMillis = { 1_000L })
        val origin = LatLng(25.033, 121.5654)

        val a = (store.add("A", origin) as AddResult.Added).favorite
        val b = (store.add("B", GeoMath.offset(origin, 0.0, 100.0)) as AddResult.Added).favorite
        val c = (store.add("C", GeoMath.offset(origin, 0.0, 200.0)) as AddResult.Added).favorite

        store.remove(b.id)

        val d = (store.add("D", GeoMath.offset(origin, 0.0, 300.0)) as AddResult.Added).favorite

        val remainingIds = store.favorites.value.map { it.id }
        assertEquals(remainingIds.size, remainingIds.toSet().size)
        assertTrue(d.id > c.id)
        assertTrue(remainingIds.containsAll(listOf(a.id, c.id, d.id)))
    }

    @Test
    fun corruptJson_loadsEmpty() {
        val storage = InMemoryStorage()
        storage.putString(FavoritesStore.KEY, "not json")

        val store = FavoritesStore(storage, nowMillis = { 1_000L })
        assertTrue(store.favorites.value.isEmpty())

        val result = store.add("Recovered", LatLng(25.033, 121.5654))
        assertTrue(result is AddResult.Added)
        assertEquals(1, store.favorites.value.size)
    }
}
