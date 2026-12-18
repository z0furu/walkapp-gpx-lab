package org.routelab.manual.geo

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class AddressLookupTest {
    private val a = LatLng(25.0, 121.5)
    private val b = LatLng(25.1, 121.6)
    private fun place(p: LatLng) = Place("P${p.lat}", "addr ${p.lat}", p)

    @Test fun initial_isIdle() = runTest {
        val lookup = AddressLookup(this, { place(it) })
        assertEquals(AddressState.Idle, lookup.state.value)
    }

    @Test fun request_loadingThenFoundAfterDebounce() = runTest {
        val queried = mutableListOf<LatLng>()
        val lookup = AddressLookup(this, { queried += it; place(it) }, debounceMs = 500)
        lookup.request(a)
        assertEquals(AddressState.Loading, lookup.state.value)
        advanceTimeBy(499); runCurrent()
        assertEquals(emptyList<LatLng>(), queried)
        advanceTimeBy(2); runCurrent()
        assertEquals(listOf(a), queried)
        assertEquals(AddressState.Found(place(a)), lookup.state.value)
        assertEquals(place(a), lookup.currentPlace())
    }

    @Test fun request_twice_onlyLastQueried() = runTest {
        val queried = mutableListOf<LatLng>()
        val lookup = AddressLookup(this, { queried += it; place(it) })
        lookup.request(a)
        advanceTimeBy(200); runCurrent()
        lookup.request(b)
        advanceUntilIdle()
        assertEquals(listOf(b), queried)
        assertEquals(AddressState.Found(place(b)), lookup.state.value)
    }

    @Test fun clear_beforeDebounce_noQuery() = runTest {
        val queried = mutableListOf<LatLng>()
        val lookup = AddressLookup(this, { queried += it; place(it) })
        lookup.request(a)
        lookup.clear()
        advanceUntilIdle()
        assertEquals(emptyList<LatLng>(), queried)
        assertEquals(AddressState.Idle, lookup.state.value)
        assertEquals(null, lookup.currentPlace())
    }

    @Test fun nullResult_isNotFound() = runTest {
        val lookup = AddressLookup(this, { null })
        lookup.request(a)
        advanceUntilIdle()
        assertEquals(AddressState.NotFound, lookup.state.value)
        assertEquals(null, lookup.currentPlace())
    }

    @Test fun exception_isFailed() = runTest {
        val lookup = AddressLookup(this, { throw IOException("offline") })
        lookup.request(a)
        advanceUntilIdle()
        assertEquals(AddressState.Failed, lookup.state.value)
    }

    @Test fun illegalState_isFailed() = runTest {
        val lookup = AddressLookup(this, { throw IllegalStateException("bad json") })
        lookup.request(a)
        advanceUntilIdle()
        assertEquals(AddressState.Failed, lookup.state.value)
    }
}
