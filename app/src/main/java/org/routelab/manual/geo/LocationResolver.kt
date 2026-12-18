package org.routelab.manual.geo

import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.withTimeoutOrNull

const val CURRENT_LOCATION_TIMEOUT_MS = 10_000L

/**
 * 兩段定位：先把 [last]（系統記得的上次位置）透過 [onInterim] 回報為暫時位置，
 * 再等 [current]（精準定位，最多 [currentTimeoutMs]）。
 * 回傳最終位置 = current ?: last；兩者都沒有時回傳 null。
 * 任一來源丟出例外（CancellationException 除外）都視為 null。
 */
suspend fun resolveLocation(
    last: suspend () -> LatLng?,
    current: suspend () -> LatLng?,
    currentTimeoutMs: Long = CURRENT_LOCATION_TIMEOUT_MS,
    onInterim: (LatLng) -> Unit,
): LatLng? {
    val lastFix = orNull(last)
    if (lastFix != null) onInterim(lastFix)
    val currentFix = withTimeoutOrNull(currentTimeoutMs) { orNull(current) }
    return currentFix ?: lastFix
}

private suspend fun orNull(block: suspend () -> LatLng?): LatLng? =
    try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }
