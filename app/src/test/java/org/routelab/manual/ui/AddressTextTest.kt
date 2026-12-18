package org.routelab.manual.ui

import org.routelab.manual.geo.AddressState
import org.routelab.manual.geo.LatLng
import org.routelab.manual.geo.Place
import org.junit.Assert.assertEquals
import org.junit.Test

class AddressTextTest {
    private val p = Place("台北101", "台北101, 信義區, 臺北市", LatLng(25.0339, 121.5645))

    @Test fun line_perState() {
        assertEquals(null, AddressText.line(AddressState.Idle))
        assertEquals("🏠 查詢地址中…", AddressText.line(AddressState.Loading))
        assertEquals("🏠 台北101, 信義區, 臺北市", AddressText.line(AddressState.Found(p)))
        assertEquals("🏠 查無地址", AddressText.line(AddressState.NotFound))
        assertEquals("🏠 無法取得地址", AddressText.line(AddressState.Failed))
    }

    @Test fun line_foundWithBlankAddress_usesName() {
        assertEquals("🏠 台北101", AddressText.line(AddressState.Found(p.copy(address = ""))))
    }

    @Test fun label_onlyWhenFound() {
        assertEquals("台北101", AddressText.label(AddressState.Found(p)))
        assertEquals(null, AddressText.label(AddressState.Loading))
        assertEquals(null, AddressText.label(AddressState.NotFound))
        assertEquals(null, AddressText.label(AddressState.Failed))
        assertEquals(null, AddressText.label(AddressState.Idle))
    }
}
