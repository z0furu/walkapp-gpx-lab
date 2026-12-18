package org.routelab.manual.ui

import org.routelab.manual.geo.LatLng

class WaypointEditor {
    private val list = mutableListOf<LatLng>()
    val points: List<LatLng> get() = list.toList()

    /** 滿 [MAX_POINTS] 時回傳 false。 */
    fun add(p: LatLng): Boolean {
        if (list.size >= MAX_POINTS) return false
        list.add(p)
        return true
    }

    fun removeAt(i: Int) {
        if (i in list.indices) list.removeAt(i)
    }

    fun move(i: Int, p: LatLng) {
        if (i in list.indices) list[i] = p
    }

    fun clear() = list.clear()

    fun canStart(): Boolean = list.size >= 2

    companion object {
        const val MAX_POINTS = 25
    }
}

sealed interface WaypointRole {
    data object Start : WaypointRole
    data object End : WaypointRole
    data class Middle(val number: Int) : WaypointRole
}

fun waypointRole(index: Int, size: Int): WaypointRole {
    require(size > 0 && index in 0 until size) { "index=$index size=$size" }
    return when {
        index == 0 -> WaypointRole.Start
        index == size - 1 -> WaypointRole.End
        else -> WaypointRole.Middle(index + 1)
    }
}
