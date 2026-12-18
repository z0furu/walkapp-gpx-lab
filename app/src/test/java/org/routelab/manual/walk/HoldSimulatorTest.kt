package org.routelab.manual.walk

import org.routelab.manual.geo.GeoMath
import org.routelab.manual.geo.LatLng
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class HoldSimulatorTest {

    private val anchor = LatLng(25.0478, 121.5170)

    @Test
    fun holdsNearAnchorWithBoundedSmoothJitter() {
        for (seed in 1..5) {
            val sim = HoldSimulator(anchor, Random(seed))
            var prev: WalkSample? = null
            val distinctPositions = mutableSetOf<LatLng>()

            repeat(600) { stepIndex ->
                val s = sim.step(1.0)
                val distFromAnchor = GeoMath.distance(anchor, s.latLng)
                assertTrue(
                    "seed=$seed step=$stepIndex distFromAnchor=$distFromAnchor",
                    distFromAnchor <= 1.5,
                )

                val p = prev
                if (p != null) {
                    val stepDist = GeoMath.distance(p.latLng, s.latLng)
                    assertTrue(
                        "seed=$seed step=$stepIndex stepDist=$stepDist",
                        stepDist <= 0.35,
                    )
                }

                assertEquals(0.0, s.speed, 0.0)
                assertTrue("seed=$seed accuracy=${s.accuracy}", s.accuracy in 3f..8f)
                assertTrue("seed=$seed bearing=${s.bearing}", s.bearing in 0.0..360.0)
                assertFalse(s.arrived)
                assertEquals(0.0, s.distanceAlong, 0.0)
                assertEquals(0.0, s.remaining, 0.0)

                distinctPositions += s.latLng
                prev = s
            }

            assertTrue(
                "seed=$seed distinctPositions=${distinctPositions.size}",
                distinctPositions.size > 100,
            )
        }
    }
}
