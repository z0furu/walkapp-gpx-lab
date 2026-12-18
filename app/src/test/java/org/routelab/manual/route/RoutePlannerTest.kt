package org.routelab.manual.route

import org.routelab.manual.geo.LatLng
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.concurrent.TimeUnit

class RoutePlannerTest {
    private lateinit var server: MockWebServer
    private val waypoints = listOf(LatLng(25.0478, 121.517), LatLng(25.034, 121.5645))

    @Before fun setUp() { server = MockWebServer().also { it.start() } }
    @After fun tearDown() { server.shutdown() }

    private fun planner(http: OkHttpClient = OkHttpClient()) =
        RoutePlanner(OsrmClient(http, server.url("/").toString()))

    private fun assertFallback(p: PlannedRoute) {
        assertTrue(p.isFallback)
        assertEquals(waypoints, p.route.points)
    }

    @Test fun plan_success_notFallback() = runTest {
        server.enqueue(MockResponse().setBody("""{"code":"Ok","routes":[{"geometry":{"coordinates":[[121.517,25.0478],[121.53,25.04],[121.5645,25.034]]}}]}"""))
        val p = planner().plan(waypoints)
        assertFalse(p.isFallback)
        assertEquals(3, p.route.points.size)
        assertEquals(LatLng(25.04, 121.53), p.route.points[1])
    }

    @Test fun plan_snappedStartFarFromWaypoint_prependsOriginalStart() = runTest {
        // OSRM 把起點吸附到約 55 m 外的道路上
        server.enqueue(MockResponse().setBody("""{"code":"Ok","routes":[{"geometry":{"coordinates":[[121.517,25.0483],[121.53,25.04],[121.5645,25.034]]}}]}"""))
        val p = planner().plan(waypoints)
        assertFalse(p.isFallback)
        assertEquals(
            listOf(waypoints[0], LatLng(25.0483, 121.517), LatLng(25.04, 121.53), LatLng(25.034, 121.5645)),
            p.route.points,
        )
    }

    @Test fun plan_snappedStartWithinOneMeter_keepsOsrmStart() = runTest {
        // 約 0.5 m 的吸附差距不補點
        server.enqueue(MockResponse().setBody("""{"code":"Ok","routes":[{"geometry":{"coordinates":[[121.517,25.047805],[121.5645,25.034]]}}]}"""))
        val p = planner().plan(waypoints)
        assertEquals(listOf(LatLng(25.047805, 121.517), LatLng(25.034, 121.5645)), p.route.points)
    }

    @Test fun plan_http500_fallsBackToStraight() = runTest {
        server.enqueue(MockResponse().setResponseCode(500))
        assertFallback(planner().plan(waypoints))
    }

    @Test fun noRouteCode_fallsBackToStraight() = runTest {
        server.enqueue(MockResponse().setBody("""{"code":"NoRoute"}"""))
        assertFallback(planner().plan(waypoints))
    }

    @Test fun malformedJson_fallsBackToStraight() = runTest {
        server.enqueue(MockResponse().setBody("not json {{"))
        assertFallback(planner().plan(waypoints))
    }

    @Test fun timeout_fallsBackToStraight() = runTest {
        server.enqueue(MockResponse().setBody("""{"code":"Ok","routes":[{"geometry":{"coordinates":[[121.517,25.0478],[121.5645,25.034]]}}]}""").setHeadersDelay(3, TimeUnit.SECONDS))
        val http = OkHttpClient.Builder().callTimeout(1, TimeUnit.SECONDS).build()
        val start = System.nanoTime()
        assertFallback(planner(http).plan(waypoints))
        assertTrue(System.nanoTime() - start < 2_500_000_000L)
    }
}
