package org.routelab.manual.geo

import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test
import java.io.IOException

class NominatimClientTest {
    private lateinit var server: MockWebServer

    @Before fun setUp() { server = MockWebServer().also { it.start() } }
    @After fun tearDown() { server.shutdown() }

    @Test fun parse_readsNameAddressAndPoint() {
        val json = """[{"lat":"25.0339","lon":"121.5645","name":"台北101","display_name":"台北101, 信義區, 臺北市, 臺灣"}]"""
        val places = parseNominatimResponse(json)
        assertEquals(
            listOf(Place("台北101", "台北101, 信義區, 臺北市, 臺灣", LatLng(25.0339, 121.5645))),
            places
        )
    }

    @Test fun parse_blankName_usesFirstDisplaySegment() {
        val json = """[
            {"lat":"35.6580","lon":"139.7016","name":"","display_name":"Shibuya Station, Tokyo, Japan"},
            {"lat":"35.6580","lon":"139.7016","display_name":"Shibuya Station, Tokyo, Japan"}
        ]"""
        val places = parseNominatimResponse(json)
        assertEquals(
            listOf(
                Place("Shibuya Station", "Shibuya Station, Tokyo, Japan", LatLng(35.6580, 139.7016)),
                Place("Shibuya Station", "Shibuya Station, Tokyo, Japan", LatLng(35.6580, 139.7016)),
            ),
            places
        )
    }

    @Test fun parse_skipsBadCoordinates() {
        val json = """[
            {"lat":"abc","lon":"121.5645","name":"Bad","display_name":"Bad Place"},
            {"lat":"25.0339","lon":"121.5645","name":"台北101","display_name":"台北101, 信義區"}
        ]"""
        val places = parseNominatimResponse(json)
        assertEquals(
            listOf(Place("台北101", "台北101, 信義區", LatLng(25.0339, 121.5645))),
            places
        )
    }

    @Test fun parse_noNameAndNoDisplayName_skipped() {
        val json = """[
            {"lat":"25.0339","lon":"121.5645","name":"","display_name":""},
            {"lat":"25.0339","lon":"121.5645"},
            {"lat":"25.0339","lon":"121.5645","name":"   ","display_name":"   "},
            {"lat":"25.0339","lon":"121.5645","name":"台北101","display_name":"台北101, 信義區"}
        ]"""
        val places = parseNominatimResponse(json)
        assertEquals(
            listOf(Place("台北101", "台北101, 信義區", LatLng(25.0339, 121.5645))),
            places
        )
    }

    @Test fun parse_emptyArray_returnsEmpty() {
        assertEquals(emptyList<Place>(), parseNominatimResponse("[]"))
    }

    @Test fun parse_nonArray_throws() {
        assertThrows(IllegalStateException::class.java) {
            parseNominatimResponse("""{"error":"x"}""")
        }
    }

    @Test fun search_encodesQueryAndSendsHeaders() = runTest {
        server.enqueue(MockResponse().setBody("[]"))
        val client = NominatimClient(
            http = OkHttpClient(),
            baseUrl = server.url("/").toString(),
        )
        client.search("台北 101 & #1")
        val req = server.takeRequest()
        val url = req.requestUrl!!
        assertEquals("台北 101 & #1", url.queryParameter("q"))
        assertEquals("jsonv2", url.queryParameter("format"))
        assertEquals("5", url.queryParameter("limit"))
        assertEquals("zh-TW,en", url.queryParameter("accept-language"))
        assertEquals("/search", url.encodedPath)
        assertEquals("WalkAppGPXLab/1.0 (+https://github.com/z0furu/walkapp-gpx-lab)", NOMINATIM_USER_AGENT)
        assertEquals(NOMINATIM_USER_AGENT, req.getHeader("User-Agent"))
    }

    @Test fun search_httpError_throwsIOException() = runTest {
        server.enqueue(MockResponse().setResponseCode(503).setBody("Service Unavailable"))
        val client = NominatimClient(
            http = OkHttpClient(),
            baseUrl = server.url("/").toString(),
        )
        val thrown = runCatching { client.search("台北101") }.exceptionOrNull()
        assertEquals(IOException::class.java, thrown?.javaClass)
    }

    @Test fun search_blankQuery_noRequest() = runTest {
        val client = NominatimClient(
            http = OkHttpClient(),
            baseUrl = server.url("/").toString(),
        )
        val result = client.search("   ")
        assertEquals(emptyList<Place>(), result)
        assertEquals(0, server.requestCount)
    }

    @Test fun search_throttlesToOnePerSecond() = runTest {
        server.enqueue(MockResponse().setBody("[]"))
        server.enqueue(MockResponse().setBody("[]"))
        var now = 10_000L
        val sleeps = mutableListOf<Long>()
        val client = NominatimClient(
            http = OkHttpClient(),
            baseUrl = server.url("/").toString(),
            clock = { now },
            sleeper = { ms ->
                sleeps += ms
                now += ms
            },
        )
        client.search("first")
        now = 10_300L
        client.search("second")
        assertEquals(listOf(700L), sleeps)
    }

    @Test fun search_clockGoesBackwards_waitsAtMostOneSecond() = runTest {
        server.enqueue(MockResponse().setBody("[]"))
        server.enqueue(MockResponse().setBody("[]"))
        var now = 10_000L
        val sleeps = mutableListOf<Long>()
        val client = NominatimClient(
            http = OkHttpClient(),
            baseUrl = server.url("/").toString(),
            clock = { now },
            sleeper = { ms ->
                sleeps += ms
                now += ms
            },
        )
        client.search("first")
        now = 5_000L
        client.search("second")
        assertEquals(listOf(1_000L), sleeps)
    }

    @Test fun parseReverse_readsNameAddressAndPoint() {
        val json = """{"lat":"25.0339","lon":"121.5645","name":"台北101","display_name":"台北101, 信義區, 臺北市, 臺灣"}"""
        assertEquals(
            Place("台北101", "台北101, 信義區, 臺北市, 臺灣", LatLng(25.0339, 121.5645)),
            parseNominatimReverse(json)
        )
    }

    @Test fun parseReverse_blankName_usesFirstDisplaySegment() {
        val json = """{"lat":"25.0339","lon":"121.5645","name":"","display_name":"7, 市府路, 信義區"}"""
        assertEquals(
            Place("7", "7, 市府路, 信義區", LatLng(25.0339, 121.5645)),
            parseNominatimReverse(json)
        )
    }

    @Test fun parseReverse_blankName_usesRoadAndHouseNumber() {
        val json = """{"lat":"25.0339","lon":"121.5645","name":"","display_name":"7, 市府路, 信義區","address":{"house_number":"7","road":"市府路"}}"""
        assertEquals(
            Place("市府路 7", "7, 市府路, 信義區", LatLng(25.0339, 121.5645)),
            parseNominatimReverse(json)
        )
    }

    @Test fun parseReverse_blankName_roadOnly() {
        val json = """{"lat":"25.0339","lon":"121.5645","name":"","display_name":"市府路, 信義區","address":{"road":"市府路"}}"""
        assertEquals(
            Place("市府路", "市府路, 信義區", LatLng(25.0339, 121.5645)),
            parseNominatimReverse(json)
        )
    }

    @Test fun parseReverse_nameWinsOverRoad() {
        val json = """{"lat":"25.0339","lon":"121.5645","name":"台北101","display_name":"台北101, 7, 市府路, 信義區","address":{"house_number":"7","road":"市府路"}}"""
        assertEquals(
            Place("台北101", "台北101, 7, 市府路, 信義區", LatLng(25.0339, 121.5645)),
            parseNominatimReverse(json)
        )
    }

    @Test fun parseReverse_error_returnsNull() {
        assertEquals(null, parseNominatimReverse("""{"error":"Unable to geocode"}"""))
    }

    @Test fun parseReverse_badCoordinates_returnsNull() {
        assertEquals(null, parseNominatimReverse("""{"lat":"x","lon":"121.5","name":"A","display_name":"A"}"""))
    }

    @Test fun parseReverse_noNameAndNoDisplayName_returnsNull() {
        assertEquals(null, parseNominatimReverse("""{"lat":"25.0","lon":"121.5","name":" ","display_name":" "}"""))
    }

    @Test fun parseReverse_nonObject_throws() {
        assertThrows(IllegalStateException::class.java) { parseNominatimReverse("[]") }
    }

    @Test fun reverse_sendsQueryAndHeaders() = runTest {
        server.enqueue(MockResponse().setBody("""{"lat":"25.0339","lon":"121.5645","name":"台北101","display_name":"台北101, 信義區"}"""))
        val client = NominatimClient(http = OkHttpClient(), baseUrl = server.url("/").toString())
        val place = client.reverse(LatLng(25.0339, 121.5645))
        val req = server.takeRequest()
        val url = req.requestUrl!!
        assertEquals("/reverse", url.encodedPath)
        assertEquals("25.0339", url.queryParameter("lat"))
        assertEquals("121.5645", url.queryParameter("lon"))
        assertEquals("jsonv2", url.queryParameter("format"))
        assertEquals("18", url.queryParameter("zoom"))
        assertEquals("zh-TW,en", url.queryParameter("accept-language"))
        assertEquals(NOMINATIM_USER_AGENT, req.getHeader("User-Agent"))
        assertEquals("台北101", place?.name)
    }

    @Test fun reverse_httpError_throwsIOException() = runTest {
        server.enqueue(MockResponse().setResponseCode(503))
        val client = NominatimClient(http = OkHttpClient(), baseUrl = server.url("/").toString())
        val thrown = runCatching { client.reverse(LatLng(25.0, 121.5)) }.exceptionOrNull()
        assertEquals(IOException::class.java, thrown?.javaClass)
    }

    @Test fun reverse_and_search_shareThrottle() = runTest {
        server.enqueue(MockResponse().setBody("""{"error":"Unable to geocode"}"""))
        server.enqueue(MockResponse().setBody("[]"))
        var now = 10_000L
        val sleeps = mutableListOf<Long>()
        val client = NominatimClient(
            http = OkHttpClient(),
            baseUrl = server.url("/").toString(),
            clock = { now },
            sleeper = { ms -> sleeps += ms; now += ms },
        )
        client.reverse(LatLng(25.0, 121.5))
        now = 10_400L
        client.search("second")
        assertEquals(listOf(600L), sleeps)
    }
}
