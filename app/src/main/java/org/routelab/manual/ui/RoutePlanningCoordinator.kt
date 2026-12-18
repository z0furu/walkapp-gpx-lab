package org.routelab.manual.ui

import org.routelab.manual.geo.LatLng
import org.routelab.manual.route.PlannedRoute
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** 負責 debounce 重新規劃；以版本號確保只有最新一次規劃能更新狀態。 */
class RoutePlanningCoordinator(
    private val scope: CoroutineScope,
    private val plan: suspend (List<LatLng>) -> PlannedRoute,
    private val onFallback: () -> Unit,
) {
    private val _plannedRoute = MutableStateFlow<PlannedRoute?>(null)
    val plannedRoute: StateFlow<PlannedRoute?> = _plannedRoute.asStateFlow()

    private val _planning = MutableStateFlow(false)
    val planning: StateFlow<Boolean> = _planning.asStateFlow()

    private var job: Job? = null
    private var version = 0

    /** 直接採用已知的路線（匯入的 GPX、存好的路線），取消進行中的規劃。 */
    fun setFixed(route: PlannedRoute) {
        job?.cancel()
        ++version
        _planning.value = false
        _plannedRoute.value = route
    }

    fun schedule(points: List<LatLng>, debounceMs: Long) {
        job?.cancel()
        val myVersion = ++version
        _plannedRoute.value = null
        if (points.size < 2) {
            _planning.value = false
            return
        }
        _planning.value = true
        job = scope.launch {
            try {
                if (debounceMs > 0) delay(debounceMs)
                val result = plan(points)
                if (myVersion == version) {
                    _plannedRoute.value = result
                    if (result.isFallback) onFallback()
                }
            } finally {
                if (myVersion == version) _planning.value = false
            }
        }
    }
}
