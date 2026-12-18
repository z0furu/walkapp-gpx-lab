package org.routelab.manual.ui

import org.routelab.manual.geo.SharedLocation
import org.routelab.manual.geo.SharedLocationParser

object SharedLocationText {
    const val FAILED = "無法辨識分享的位置"

    fun selected(label: String?): String =
        if (label.isNullOrBlank()) "已選取分享的位置" else "已選取：$label"
}

sealed interface SharedIntentResult {
    data object NotShare : SharedIntentResult
    data object Failed : SharedIntentResult
    data class Location(val value: SharedLocation) : SharedIntentResult
}

object SharedIntent {
    private const val ACTION_VIEW = "android.intent.action.VIEW"
    private const val ACTION_SEND = "android.intent.action.SEND"

    fun parse(
        action: String?,
        dataString: String?,
        type: String?,
        text: String?,
        subject: String?,
    ): SharedIntentResult {
        val parsed = when {
            action == ACTION_VIEW && dataString?.startsWith("geo:", ignoreCase = true) == true ->
                SharedLocationParser.fromGeoUri(dataString)
            action == ACTION_SEND && type?.startsWith("text/", ignoreCase = true) == true ->
                SharedLocationParser.fromText(text ?: "", subject)
            else -> return SharedIntentResult.NotShare
        }
        return if (parsed != null) SharedIntentResult.Location(parsed) else SharedIntentResult.Failed
    }
}
