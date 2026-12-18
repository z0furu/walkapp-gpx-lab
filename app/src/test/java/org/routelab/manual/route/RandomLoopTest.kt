package org.routelab.manual.route

import org.routelab.manual.geo.GeoMath
import org.routelab.manual.geo.LatLng
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class RandomLoopTest {
    private val center = LatLng(25.033, 121.5654)

    @Test
    fun returnsFivePoints_startingAndEndingAtCenter() {
        val pts = RandomLoop.waypoints(center, 500, Random(1))
        assertEquals(5, pts.size)
        assertEquals(center, pts.first())
        assertEquals(center, pts.last())
    }

    private fun assertBand(c: LatLng, r: Int) {
        for (seed in 0 until 100) {
            val mids = RandomLoop.waypoints(c, r, Random(seed)).subList(1, 4)
            for (p in mids) {
                val d = GeoMath.distance(c, p)
                assertTrue("seed $seed d=$d", d >= 0.6 * r - 1 && d <= r + 1)
            }
        }
    }

    @Test
    fun middlePointsAreWithinRadiusBand() = assertBand(center, 500)

    @Test
    fun worksAtHighLatitude() = assertBand(LatLng(60.0, 10.0), 500)

    @Test
    fun consecutiveBearingsStepAbout120Degrees() {
        for (seed in 0 until 100) {
            val mids = RandomLoop.waypoints(center, 500, Random(seed)).subList(1, 4)
            val b = mids.map { GeoMath.bearing(center, it) }
            for (i in 0 until 2) {
                val diff = GeoMath.angleDiff(b[i], b[i + 1])
                assertTrue("seed $seed diff=$diff", diff >= 99.0 && diff <= 141.0)
            }
        }
    }

    @Test
    fun sameSeed_sameRoute() {
        assertEquals(
            RandomLoop.waypoints(center, 500, Random(7)),
            RandomLoop.waypoints(center, 500, Random(7)),
        )
    }

    @Test
    fun differentSeed_differentRoute() {
        assertNotEquals(
            RandomLoop.waypoints(center, 500, Random(7)),
            RandomLoop.waypoints(center, 500, Random(8)),
        )
    }

    @Test
    fun radiusIsClamped() {
        for (seed in 0 until 20) {
            for (p in RandomLoop.waypoints(center, 0, Random(seed))) {
                assertTrue(GeoMath.distance(center, p) <= 101.0)
            }
            for (p in RandomLoop.waypoints(center, 0, Random(seed)).subList(1, 4)) {
                assertTrue(GeoMath.distance(center, p) >= 0.6 * 100 - 1)
            }
            for (p in RandomLoop.waypoints(center, 10000, Random(seed))) {
                val d = GeoMath.distance(center, p)
                assertTrue(d <= 3001.0)
            }
            for (p in RandomLoop.waypoints(center, 10000, Random(seed)).subList(1, 4)) {
                assertTrue(GeoMath.distance(center, p) >= 0.6 * 3000 - 1)
            }
        }
    }
}
