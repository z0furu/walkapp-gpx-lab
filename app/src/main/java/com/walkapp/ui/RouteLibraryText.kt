package com.walkapp.ui

import com.walkapp.route.GpxParser
import com.walkapp.route.SavedRoutesStore

/** 匯入 GPX 與「我的路線」的文字。 */
object RouteLibraryText {
    const val IMPORT_BUTTON = "匯入 GPX"
    const val LIBRARY_BUTTON = "我的路線"
    const val SAVE_BUTTON = "存成路線"
    const val IMPORT_FAILED = "匯入 GPX 失敗：無法讀取檔案"
    const val TOO_LARGE = "匯入 GPX 失敗：檔案超過 10 MB"

    /** 檔案選擇器接受的類型；很多 App 會把 GPX 標成 octet-stream 或 xml。 */
    val IMPORT_MIME_TYPES = arrayOf(
        "application/gpx+xml",
        "application/xml",
        "text/xml",
        "application/octet-stream",
    )

    fun imported(meters: Double): String = "已匯入 GPX（${km(meters)} km）"

    fun imported(meters: Double, retainedPoints: Int): String =
        "${imported(meters)} · 保留 $retainedPoints 個點"

    fun importError(reason: GpxParser.Reason): String = when (reason) {
        GpxParser.Reason.NOT_GPX -> "匯入 GPX 失敗：不是 GPX 檔"
        GpxParser.Reason.TOO_FEW_POINTS -> "匯入 GPX 失敗：可用的點少於 2 個，獨立地標不計入。請匯出軌跡或路線，並檢查重複或無效的座標"
    }

    fun saved(name: String): String = "已存成路線「$name」"

    fun full(): String = "最多存 ${SavedRoutesStore.MAX} 條路線，請先刪除不用的"

    fun loaded(name: String, meters: Double): String = "已載入「$name」（${km(meters)} km）"

    fun empty(): String = "還沒有儲存的路線。規劃路線或使用「$IMPORT_BUTTON」後，按「$SAVE_BUTTON」即可加入清單。"

    fun subtitle(meters: Double, waypointCount: Int): String =
        "${km(meters)} km · $waypointCount 個點"

    fun confirmDelete(name: String): String = "刪除路線「$name」？"

    private fun km(meters: Double): String = formatKm(meters)
}
