package com.walkapp.walk

import com.walkapp.geo.LatLng
import com.walkapp.route.Route
import kotlinx.coroutines.flow.MutableStateFlow

enum class WalkStatus { IDLE, WALKING, PAUSED, ARRIVED, HOLDING }

/** 沒在走路（閒置或維持在跳轉點），可以編輯路線點。 */
val WalkStatus.isEditable: Boolean
    get() = this == WalkStatus.IDLE || this == WalkStatus.HOLDING

enum class PaceMode { MANUAL, TARGET }

data class PaceTarget(val steps: Long, val minutes: Double)

data class WalkState(
    val status: WalkStatus = WalkStatus.IDLE,
    val current: LatLng? = null,
    val remaining: Double = 0.0,
    val total: Double = 0.0,
    val error: String? = null,
    val steps: Long = 0L,
    val targetSteps: Long? = null,
    val speed: Double = 0.0,
    val anchor: LatLng? = null,
    val returningToStart: Boolean = false,
    val holdingAtOrigin: Boolean = false,
)

class WalkRepository {
    val state = MutableStateFlow(WalkState())
    val baseSpeed = MutableStateFlow(0.9)
    val stepsWarning = MutableStateFlow<String?>(null)
    val paceMode = MutableStateFlow(PaceMode.MANUAL)
    val targetSteps = MutableStateFlow(3000L)
    val targetMinutes = MutableStateFlow(30)

    @Volatile
    var pendingRoute: Route? = null

    @Volatile
    var pendingJump: LatLng? = null
}
