package com.walkapp.auto

import com.walkapp.route.Route
import com.walkapp.ui.TargetPaceText
import com.walkapp.walk.PaceTarget
import com.walkapp.walk.WalkStatus

sealed interface AutoStartResult {
    data class Start(val route: Route, val target: PaceTarget) : AutoStartResult
    data class Reject(val reason: String) : AutoStartResult
}

fun decideAutoStart(
    steps: Long?,
    minutes: Int?,
    daily: DailyRoute?,
    status: WalkStatus,
): AutoStartResult {
    val validSteps = steps?.let { TargetPaceText.parseSteps(it.toString()) }
    val validMinutes = minutes?.let { TargetPaceText.parseMinutes(it.toString()) }
    if (validSteps == null || validMinutes == null) {
        return AutoStartResult.Reject("BAD_ARGS")
    }
    if (daily == null || daily.route.totalLength <= 0.0) {
        return AutoStartResult.Reject("NO_ROUTE")
    }
    when (status) {
        WalkStatus.WALKING, WalkStatus.PAUSED -> return AutoStartResult.Reject("BUSY")
        WalkStatus.IDLE, WalkStatus.HOLDING, WalkStatus.ARRIVED -> Unit
    }
    return AutoStartResult.Start(
        route = daily.route,
        target = PaceTarget(validSteps, validMinutes.toDouble()),
    )
}
