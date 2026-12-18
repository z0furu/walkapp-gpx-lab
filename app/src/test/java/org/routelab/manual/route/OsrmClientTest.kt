package org.routelab.manual.route

import org.routelab.manual.geo.LatLng
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

class OsrmClientTest {
    private lateinit var server: MockWebServer

    @Before fun setUp() { server = MockWebServer().also { it.start() } }
    @After fun tearDown() { server.shutdown() }

    @Test fun parse_okResponse_swapsLonLat() {
        val json = """{"code":"Ok","routes":[{"geometry":{"type":"LineString","coordinates":[[121.517,25.0478],[121.5645,25.034]]}}]}"""
        val pts = parseOsrmResponse(json)
        assertEquals(listOf(LatLng(25.0478, 121.517), LatLng(25.034, 121.5645)), pts)
    }

    @Test fun footRoute_buildsExpectedPath() = runTest {
        server.enqueue(MockResponse().setBody("""{"code":"Ok","routes":[{"geometry":{"coordinates":[[121.517,25.0478],[121.5645,25.034]]}}]}"""))
        val client = OsrmClient(OkHttpClient(), server.url("/").toString())
        client.footRoute(listOf(LatLng(25.0478, 121.517), LatLng(25.034, 121.5645)))
        assertEquals(
            "/route/v1/foot/121.517,25.0478;121.5645,25.034?overview=full&geometries=geojson",
            server.takeRequest().path
        )
    }

    @Test fun defaultHttpClient_hasTenSecondCallTimeout() {
        assertEquals(10_000, defaultOsrmHttpClient().callTimeoutMillis)
    }
}
