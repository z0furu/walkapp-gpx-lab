package org.routelab.manual.ui

import org.routelab.manual.geo.LatLng
import org.routelab.manual.geo.coordsText

object FavoriteText {
    fun coords(p: LatLng): String = p.coordsText()

    fun defaultName(p: LatLng): String = coords(p)

    fun added(name: String): String = "已加入收藏：$name"

    fun full(): String = "收藏已滿（最多 50 個）"

    fun duplicate(): String = "這個位置已經收藏過了"

    fun confirmDelete(name: String): String = "刪除「$name」？"

    fun empty(): String = "還沒有收藏。點地圖選一個點，再按「☆ 收藏」。"

    fun shortcutJumped(name: String): String = "已瞬移到：$name"
}
