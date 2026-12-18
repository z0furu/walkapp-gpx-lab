package org.routelab.manual.walk

import org.routelab.manual.geo.GeoMath
import org.routelab.manual.geo.LatLng
import org.routelab.manual.route.Route
import org.routelab.manual.steps.StepAccumulator
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneOffset
import kotlin.random.Random

class TargetPaceSimulationTest {

    private fun routeWithFourTurns(): Route {
        val p0 = LatLng(25.0478, 121.5170)
        val p1 = GeoMath.offset(p0, 0.0, 80.0)
        val p2 = GeoMath.offset(p1, 90.0, 80.0)
        val p3 = GeoMath.offset(p2, 180.0, 80.0)
        val p4 = GeoMath.offset(p3, 270.0, 80.0)
        val p5 = GeoMath.offset(p4, 0.0, 80.0)
        return Route(listOf(p0, p1, p2, p3, p4, p5))
    }

    @Test
    fun reachesTargetCloseToTime() {
        val route = routeWithFourTurns()
        val targetSteps = 3000L
        val targetMinutes = 30.0
        val targetSec = (targetMinutes * 60.0).toInt()
        val minSec = (targetSec * 0.95).toInt()
        val maxSec = (targetSec * 1.05).toInt()

        for (seed in 1..5) {
            for (baseStride in listOf(0.65, 0.70, 0.75)) {
                val plan = TargetPace.plan(targetSteps, targetMinutes, route.totalLength, baseStride)
                assertNotNull("plan was null for seed=$seed b=$baseStride", plan)
                plan!!

                val simRoute = route.pingPong(plan.distance * 1.3)
                val sim = WalkSimulator(simRoute, Random(seed))
                val acc = StepAccumulator(Random(seed), ZoneOffset.UTC, baseStride = baseStride)
                val adjuster = PaceAdjuster(plan.speed, targetSteps, targetMinutes * 60.0, baseStride)

                var lastDistance = 0.0
                var reachedSec = -1
                val cumSteps = ArrayList<Long>(maxSec + 120)
                cumSteps.add(0L)

                val limitSec = targetSec * 2
                for (sec in 1..limitSec) {
                    val speed = adjuster.onTick(1.0, acc.totalSteps)
                    val sample = sim.step(1.0, speed, moving = true)
                    val moved = (sample.distanceAlong - lastDistance).coerceAtLeast(0.0)
                    lastDistance = sample.distanceAlong
                    acc.onTick(sec * 1000L, moved, 1.0)
                    cumSteps.add(acc.totalSteps)

                    val windowSteps = if (sec >= 60) cumSteps[sec] - cumSteps[sec - 60] else cumSteps[sec]
                    assertTrue(
                        "60s window exceeded 140 ($windowSteps) at sec=$sec seed=$seed b=$baseStride",
                        windowSteps <= 140L,
                    )

                    if (acc.totalSteps >= targetSteps) {
                        reachedSec = sec
                        break
                    }
                }

                assertTrue(
                    "seed=$seed b=$baseStride reachedSec=$reachedSec not in $minSec..$maxSec",
                    reachedSec in minSec..maxSec,
                )
            }
        }
    }
}
