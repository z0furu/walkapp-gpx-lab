package com.walkapp.ui

import com.walkapp.auto.DailyRoute

object DailyRouteText {
    fun status(daily: DailyRoute?): String =
        if (daily == null) {
            "每日路線：未設定"
        } else {
            "每日路線：已設定 ${formatKm(daily.route.totalLength)} km"
        }

    fun saved(meters: Double): String = "已設為每日路線（${formatKm(meters)} km）"
}
