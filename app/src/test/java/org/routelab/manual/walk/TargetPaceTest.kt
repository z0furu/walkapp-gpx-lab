package org.routelab.manual.walk

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TargetPaceTest {

    @Test
    fun strideAt_matchesAccumulatorFormula() {
        assertEquals(0.7, TargetPace.strideAt(0.7, 0.9), 1e-9)
        assertEquals(0.7 * 1.2, TargetPace.strideAt(0.7, 1.8), 1e-9)
    }

    @Test
    fun baseSpeedForRate_roundTrips() {
        val baseStrides = listOf(0.65, 0.70, 0.75)
        val rates = listOf(1.0, 1.5)
        for (b in baseStrides) {
            for (r in rates) {
                val baseSpeed = TargetPace.baseSpeedForRate(r, b)
                val roundTripped = TargetPace.stepsPerSecAt(baseSpeed, b)
                assertEquals("baseStride=$b rate=$r", r, roundTripped, 1e-9)
            }
        }
    }

    @Test
    fun plan_inRange_noClamp() {
        val plan = TargetPace.plan(3000L, 30.0, 1000.0, 0.70)
        assertNotNull(plan)
        plan!!
        assertEquals(PaceClamp.NONE, plan.clamp)
        assertEquals(30.0, plan.estimatedMinutes, 0.01)
        val expectedDistance = 3000.0 * TargetPace.strideAt(0.70, plan.speed * TargetPace.EFFICIENCY)
        assertEquals(expectedDistance, plan.distance, 1e-6)
        assertEquals(plan.distance / 1000.0, plan.laps, 1e-9)
        assertTrue("speed out of range: ${plan.speed}", plan.speed in 0.5..1.5)
    }

    @Test
    fun plan_tooFast_clampsAndEstimatesLonger() {
        val plan = TargetPace.plan(9000L, 30.0, 1000.0)
        assertNotNull(plan)
        plan!!
        assertEquals(PaceClamp.TOO_FAST, plan.clamp)
        assertEquals(1.5, plan.speed, 1e-9)
        assertTrue("estimatedMinutes should be > 30: ${plan.estimatedMinutes}", plan.estimatedMinutes > 30.0)
        assertTrue("rawSpeed should be > 1.5: ${plan.rawSpeed}", plan.rawSpeed > 1.5)
    }

    @Test
    fun plan_tooSlow_clampsAndEstimatesShorter() {
        val plan = TargetPace.plan(1000L, 120.0, 1000.0)
        assertNotNull(plan)
        plan!!
        assertEquals(PaceClamp.TOO_SLOW, plan.clamp)
        assertEquals(0.5, plan.speed, 1e-9)
        assertTrue("estimatedMinutes should be < 120: ${plan.estimatedMinutes}", plan.estimatedMinutes < 120.0)
    }

    @Test
    fun plan_invalidInputs_returnNull() {
        assertNull(TargetPace.plan(3000L, 30.0, 0.0))
        assertNull(TargetPace.plan(0L, 30.0, 1000.0))
        assertNull(TargetPace.plan(3000L, 0.0, 1000.0))
    }

    @Test
    fun maxSpeed_cadenceWithinHumanLimit() {
        val cadence = TargetPace.stepsPerSecAt(1.5, 0.65) * 60.0
        assertTrue("cadence exceeds human limit: $cadence", cadence <= 140.0)
    }

    @Test
    fun adjuster_onlyAdjustsEvery60s() {
        val adjuster = PaceAdjuster(1.0, 3000L, 1800.0, 0.7)
        repeat(59) {
            adjuster.onTick(1.0, 0L)
        }
        assertEquals(1.0, adjuster.speed, 1e-9)
    }

    @Test
    fun adjuster_changeAtMost5Percent() {
        val behind = PaceAdjuster(1.0, 3000L, 1800.0, 0.7)
        repeat(60) {
            behind.onTick(1.0, 0L)
        }
        assertEquals(1.05, behind.speed, 1e-9)

        val ahead = PaceAdjuster(1.0, 3000L, 1800.0, 0.7)
        repeat(60) {
            ahead.onTick(1.0, 2990L)
        }
        assertEquals(0.95, ahead.speed, 1e-9)
    }

    @Test
    fun adjuster_staysInRange() {
        val fast = PaceAdjuster(1.5, 3000L, 1800.0, 0.7)
        repeat(600) {
            fast.onTick(1.0, 0L)
        }
        assertTrue("speed exceeded max: ${fast.speed}", fast.speed <= 1.5)
        assertTrue("speed below min: ${fast.speed}", fast.speed >= 0.5)

        val slow = PaceAdjuster(0.5, 3000L, 1800.0, 0.7)
        repeat(600) {
            slow.onTick(1.0, 3000L)
        }
        assertTrue("speed below min: ${slow.speed}", slow.speed >= 0.5)
        assertTrue("speed exceeded max: ${slow.speed}", slow.speed <= 1.5)
    }

    @Test
    fun adjuster_timeUp_movesTowardMax() {
        val adjuster = PaceAdjuster(1.0, 3000L, 60.0, 0.7)
        repeat(180) {
            adjuster.onTick(1.0, 100L)
        }
        assertFalse("speed is NaN", adjuster.speed.isNaN())
        assertTrue("speed should be > 1.0: ${adjuster.speed}", adjuster.speed > 1.0)
        assertTrue("speed should be <= 1.5: ${adjuster.speed}", adjuster.speed <= 1.5)
    }
}
