package org.routelab.manual.ui

import org.routelab.manual.geo.LatLng
import org.routelab.manual.geo.Place

object PlaceSearchText {
    const val TITLE = "跳到座標或地點"
    const val HINT = "輸入座標或地名"
    const val NO_RESULT = "找不到符合的地點"
    const val FAILED = "搜尋失敗，請檢查網路後再試"

    fun subtitle(place: Place, from: LatLng?): String {
        val distance = JumpDistanceText.fromCurrent(from, place.point)
        return when {
            distance == null -> place.address
            place.address.isBlank() -> distance
            else -> "${place.address} · $distance"
        }
    }
}
