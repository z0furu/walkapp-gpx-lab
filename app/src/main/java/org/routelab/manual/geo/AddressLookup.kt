package org.routelab.manual.geo

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface AddressState {
    data object Idle : AddressState
    data object Loading : AddressState
    data class Found(val place: Place) : AddressState
    data object NotFound : AddressState
    data object Failed : AddressState
}

/** 選點時反查地址：去抖動、只保留最後一次請求。只在主執行緒呼叫。 */
class AddressLookup(
    private val scope: CoroutineScope,
    private val reverse: suspend (LatLng) -> Place?,
    private val debounceMs: Long = 500,
) {
    private val _state = MutableStateFlow<AddressState>(AddressState.Idle)
    val state: StateFlow<AddressState> = _state.asStateFlow()
    private var job: Job? = null

    fun request(point: LatLng) {
        job?.cancel()
        _state.value = AddressState.Loading
        job = scope.launch {
            delay(debounceMs)
            _state.value = try {
                reverse(point)?.let { AddressState.Found(it) } ?: AddressState.NotFound
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AddressState.Failed
            }
        }
    }

    fun clear() {
        job?.cancel()
        job = null
        _state.value = AddressState.Idle
    }

    fun currentPlace(): Place? = (_state.value as? AddressState.Found)?.place
}
