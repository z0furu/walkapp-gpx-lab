package org.routelab.manual.geo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class SharedLocationParserTest {

    private fun assertCoords(expectedLat: Double, expectedLon: Double, actual: SharedLocation?) {
        assertNotNull(actual)
        assertEquals(expectedLat, actual!!.point.lat, 1e-9)
        assertEquals(expectedLon, actual.point.lon, 1e-9)
    }

    @Test
    fun geo_plain() {
        val result = SharedLocationParser.fromGeoUri("geo:25.0339,121.5645")
        assertCoords(25.0339, 121.5645, result)
        assertNull(result!!.label)
    }

    @Test
    fun geo_withUncertaintyAndZoom() {
        val result = SharedLocationParser.fromGeoUri("geo:25.0339,121.5645;u=35?z=17")
        assertCoords(25.0339, 121.5645, result)
        assertNull(result!!.label)
    }

    @Test
    fun geo_queryOverridesPath() {
        val result = SharedLocationParser.fromGeoUri("geo:0,0?q=25.1,121.6(Taipei 101)")
        assertCoords(25.1, 121.6, result)
        assertEquals("Taipei 101", result!!.label)
    }

    @Test
    fun geo_queryWithoutLabel() {
        val result = SharedLocationParser.fromGeoUri("geo:0,0?q=25.1,121.6")
        assertCoords(25.1, 121.6, result)
        assertNull(result!!.label)
    }

    @Test
    fun geo_encodedLabel() {
        val result = SharedLocationParser.fromGeoUri("geo:0,0?q=25.1,121.6(%E5%8F%B0%E5%8C%97+101)")
        assertCoords(25.1, 121.6, result)
        assertEquals("台北 101", result!!.label)
    }

    @Test
    fun geo_zeroZeroWithoutQuery_null() {
        assertNull(SharedLocationParser.fromGeoUri("geo:0,0"))
        assertNull(SharedLocationParser.fromGeoUri("geo:0,0?z=3"))
    }

    @Test
    fun geo_placeNameOnly_null() {
        assertNull(SharedLocationParser.fromGeoUri("geo:0,0?q=台北車站"))
    }

    @Test
    fun geo_outOfRange_null() {
        assertNull(SharedLocationParser.fromGeoUri("geo:95,121"))
        assertNull(SharedLocationParser.fromGeoUri("geo:25,200"))
    }

    @Test
    fun geo_notGeo_null() {
        assertNull(SharedLocationParser.fromGeoUri("https://example.com"))
        assertNull(SharedLocationParser.fromGeoUri("geo:abc"))
    }

    @Test
    fun text_plainCoordinates() {
        val result = SharedLocationParser.fromText("25.0339, 121.5645")
        assertCoords(25.0339, 121.5645, result)
        assertNull(result!!.label)
    }

    @Test
    fun text_googleAtUrl() {
        val result = SharedLocationParser.fromText("https://www.google.com/maps/@25.0339,121.5645,17z")
        assertCoords(25.0339, 121.5645, result)
    }

    @Test
    fun text_googlePlaceUrl() {
        val result = SharedLocationParser.fromText(
            "https://www.google.com/maps/place/X/@25.0339,121.5645,17z/data=!3m1!4b1"
        )
        assertCoords(25.0339, 121.5645, result)
    }

    @Test
    fun text_queryParam() {
        assertCoords(25.0339, 121.5645, SharedLocationParser.fromText("https://maps.google.com/?q=25.0339,121.5645"))
        assertCoords(25.0339, 121.5645, SharedLocationParser.fromText("https://maps.apple.com/?ll=25.0339,121.5645"))
        assertCoords(25.0339, 121.5645, SharedLocationParser.fromText("https://www.google.com/maps/search/?api=1&query=25.0339,121.5645"))
        assertCoords(25.0339, 121.5645, SharedLocationParser.fromText("https://www.google.com/maps/dir/?api=1&destination=25.0339,121.5645"))
    }

    @Test
    fun text_urlEncodedQuery() {
        val result = SharedLocationParser.fromText(
            "https://www.google.com/maps/search/?api=1&query=25.0339%2C121.5645"
        )
        assertCoords(25.0339, 121.5645, result)
    }

    @Test
    fun text_embeddedGeo() {
        val result = SharedLocationParser.fromText("約在這 geo:25.0339,121.5645?q=25.0339,121.5645(家) 見")
        assertCoords(25.0339, 121.5645, result)
        assertEquals("家", result!!.label)
    }

    @Test
    fun text_coordinatesInSentence() {
        val result = SharedLocationParser.fromText("我在 25.0339, 121.5645 附近")
        assertCoords(25.0339, 121.5645, result)
    }

    @Test
    fun text_subjectAsLabel() {
        val withSubject = SharedLocationParser.fromText("25.0339,121.5645", subject = "公司")
        assertCoords(25.0339, 121.5645, withSubject)
        assertEquals("公司", withSubject!!.label)

        val blankSubject = SharedLocationParser.fromText("25.0339,121.5645", subject = "   ")
        assertCoords(25.0339, 121.5645, blankSubject)
        assertNull(blankSubject!!.label)
    }

    @Test
    fun text_shortLink_null() {
        assertNull(SharedLocationParser.fromText("https://maps.app.goo.gl/AbC123xyz"))
        assertNull(SharedLocationParser.fromText("https://goo.gl/maps/12345"))
    }

    @Test
    fun text_garbage_null() {
        assertNull(SharedLocationParser.fromText("hello"))
        assertNull(SharedLocationParser.fromText(""))
    }

    @Test
    fun text_integerPairNotMatched() {
        assertNull(SharedLocationParser.fromText("2026, 12"))
    }
}
