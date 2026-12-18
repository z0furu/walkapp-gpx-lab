package org.routelab.manual.ui

import java.util.Locale

object RandomLoopText {
    const val BUTTON = "🎲 隨機繞圈"
    const val TITLE = "隨機繞圈路線"
    const val DESCRIPTION = "從目前位置出發，繞一圈回到原點"
    const val CONFIRM = "產生"
    const val CANCEL = "取消"
    const val NO_LOCATION = "請先定位或在地圖上點一個起點"

    fun radiusLabel(m: Int): String = when {
        m < 1000 -> "$m m"
        m % 1000 == 0 -> "${m / 1000} km"
        else -> String.format(Locale.US, "%.1f km", m / 1000.0)
    }

    fun generated(radiusM: Int): String =
        "已產生隨機繞圈路線（半徑 ${radiusLabel(radiusM)}），再按一次可換一條"
}
