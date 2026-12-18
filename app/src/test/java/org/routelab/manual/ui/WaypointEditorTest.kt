package org.routelab.manual.ui

import org.routelab.manual.geo.LatLng
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WaypointEditorTest {
    private fun p(i: Int) = LatLng(25.0 + i * 0.001, 121.5)

    @Test
    fun add_rejectsBeyond25() {
        val e = WaypointEditor()
        repeat(25) { assertTrue(e.add(p(it))) }
        assertFalse(e.add(p(25)))
        assertEquals(25, e.points.size)
    }

    @Test
    fun canStart_needsTwo() {
        val e = WaypointEditor()
        assertFalse(e.canStart())
        e.add(p(0))
        assertFalse(e.canStart())
        e.add(p(1))
        assertTrue(e.canStart())
    }

    @Test
    fun removeAt_shiftsNumbers() {
        val e = WaypointEditor()
        repeat(3) { e.add(p(it)) }
        e.removeAt(0)
        assertEquals(listOf(p(1), p(2)), e.points)
    }

    @Test
    fun move_replacesPoint() {
        val e = WaypointEditor()
        repeat(2) { e.add(p(it)) }
        e.move(1, p(9))
        assertEquals(listOf(p(0), p(9)), e.points)
    }

    @Test
    fun clear_empties() {
        val e = WaypointEditor()
        repeat(2) { e.add(p(it)) }
        e.clear()
        assertTrue(e.points.isEmpty())
    }
}
