package org.routelab.manual.ui

import org.routelab.manual.geo.LatLng
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class WaypointRoleTest {
    private fun p(i: Int) = LatLng(25.0 + i * 0.001, 121.5)

    @Test
    fun role_singlePointIsStart() {
        assertEquals(WaypointRole.Start, waypointRole(0, 1))
    }

    @Test
    fun role_twoPoints() {
        assertEquals(WaypointRole.Start, waypointRole(0, 2))
        assertEquals(WaypointRole.End, waypointRole(1, 2))
    }

    @Test
    fun role_middleKeepsOriginalNumber() {
        assertEquals(WaypointRole.Middle(2), waypointRole(1, 4))
        assertEquals(WaypointRole.Middle(3), waypointRole(2, 4))
        assertEquals(WaypointRole.End, waypointRole(3, 4))
    }

    @Test
    fun role_afterRemovingLast_newLastIsEnd() {
        val e = WaypointEditor()
        repeat(3) { e.add(p(it)) }
        e.removeAt(2)
        assertEquals(WaypointRole.End, waypointRole(1, e.points.size))
    }

    @Test
    fun role_maxPoints() {
        assertEquals(WaypointRole.End, waypointRole(24, 25))
        assertEquals(WaypointRole.Middle(24), waypointRole(23, 25))
    }

    @Test
    fun role_invalidIndexThrows() {
        assertThrows(IllegalArgumentException::class.java) { waypointRole(0, 0) }
        assertThrows(IllegalArgumentException::class.java) { waypointRole(3, 3) }
        assertThrows(IllegalArgumentException::class.java) { waypointRole(-1, 2) }
    }
}
