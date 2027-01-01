package com.walkapp.auto

import com.walkapp.route.Route
import com.walkapp.ui.TargetPaceText
import com.walkapp.walk.PaceTarget
import com.walkapp.walk.WalkStatus

sealed interface AutoStartResult {
    data class Start(val route: Route, val target: PaceTarget?, val returnSpeed: Double? = null) : AutoStartResult
    data class Reject(val reason: String) : AutoStartResult
}

fun decideAutoStart(
    steps: Long?,
    minutes: Int?,
    daily: DailyRoute?,
    status: WalkStatus,
    returnSpeedTenths: Int? = null,
): AutoStartResult {
    val validSteps = steps?.let { TargetPaceText.parseSteps(it.toString()) }
    val validMinutes = minutes?.let { TargetPaceText.parseMinutes(it.toString()) }
    val target = if (returnSpeedTenths != null) {
        if (returnSpeedTenths !in 5..15 || steps != null || minutes != null) {
            return AutoStartResult.Reject("BAD_ARGS")
        }
        null
    } else if (validSteps != null && validMinutes != null) {
        PaceTarget(validSteps, validMinutes.toDouble())
    } else {
        return AutoStartResult.Reject("BAD_ARGS")
    }
    if (daily == null || !daily.route.totalLength.isFinite() || daily.route.totalLength <= 0.0) {
        return AutoStartResult.Reject("NO_ROUTE")
    }
    when (status) {
        WalkStatus.WALKING, WalkStatus.PAUSED -> return AutoStartResult.Reject("BUSY")
        WalkStatus.IDLE, WalkStatus.HOLDING, WalkStatus.ARRIVED -> Unit
    }
    if (returnSpeedTenths == null) return AutoStartResult.Start(daily.route, target)

    // Preserve the saved geometry. A closed route already ends at its origin.
    val points = daily.route.points
    val loop = if (points.first() == points.last()) daily.route else {
        Route(points + points.subList(0, points.lastIndex).asReversed())
    }
    return AutoStartResult.Start(loop, null, returnSpeedTenths / 10.0)
}
