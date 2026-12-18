package org.routelab.manual.geo

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class LocationResolverTest {
    private val a = LatLng(25.0, 121.5)
    private val b = LatLng(25.1, 121.6)

    @Test
    fun lastThenCurrent_reportsLastAsInterim_returnsCurrent() = runTest {
        val interim = mutableListOf<LatLng>()
        val result = resolveLocation(last = { a }, current = { b }, onInterim = { interim += it })
        assertEquals(listOf(a), interim)
        assertEquals(b, result)
    }

    @Test
    fun noLast_noInterim_returnsCurrent() = runTest {
        val interim = mutableListOf<LatLng>()
        val result = resolveLocation(last = { null }, current = { b }, onInterim = { interim += it })
        assertEquals(emptyList<LatLng>(), interim)
        assertEquals(b, result)
    }

    @Test
    fun currentNull_fallsBackToLast() = runTest {
        val result = resolveLocation(last = { a }, current = { null }, onInterim = {})
        assertEquals(a, result)
    }

    @Test
    fun currentThrows_fallsBackToLast() = runTest {
        val result = resolveLocation(
            last = { a },
            current = { throw IllegalStateException("boom") },
            onInterim = {},
        )
        assertEquals(a, result)
    }

    @Test
    fun lastThrows_noInterim_returnsCurrent() = runTest {
        val interim = mutableListOf<LatLng>()
        val result = resolveLocation(
            last = { throw SecurityException("no perm") },
            current = { b },
            onInterim = { interim += it },
        )
        assertEquals(emptyList<LatLng>(), interim)
        assertEquals(b, result)
    }

    @Test
    fun currentHangs_timesOutAfter10s_fallsBackToLast() = runTest {
        val result = resolveLocation(last = { a }, current = { awaitCancellation() }, onInterim = {})
        assertEquals(a, result)
        assertEquals(CURRENT_LOCATION_TIMEOUT_MS, currentTime)
    }

    @Test
    fun bothMissing_returnsNull() = runTest {
        val result = resolveLocation(last = { null }, current = { null }, onInterim = {})
        assertNull(result)
    }
}
