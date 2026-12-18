package org.routelab.manual.ui

import org.routelab.manual.geo.AddressState

object AddressText {
    fun line(state: AddressState): String? = when (state) {
        AddressState.Idle -> null
        AddressState.Loading -> "🏠 查詢地址中…"
        is AddressState.Found -> "🏠 ${state.place.address.ifBlank { state.place.name }}"
        AddressState.NotFound -> "🏠 查無地址"
        AddressState.Failed -> "🏠 無法取得地址"
    }

    fun label(state: AddressState): String? = (state as? AddressState.Found)?.place?.name
}
