package com.walkapp.auto

import com.walkapp.geo.LatLng
import com.walkapp.route.Route
import com.walkapp.walk.PaceTarget
import com.walkapp.walk.WalkStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class AutoStartTest {

    private val sampleRoute = Route(
        listOf(
            LatLng(0.0330, 0.0654),
            LatLng(0.0340, 0.0664),
        ),
    )

    private val sampleDaily = DailyRoute(
        waypoints = sampleRoute.points,
        route = sampleRoute,
        savedAtMillis = 1_764_400_000_000L,
    )

    @Test
    fun validArgsAndRoute_idle_starts() {
        val result = decideAutoStart(3000L, 30, sampleDaily, WalkStatus.IDLE)
        val start = result as AutoStartResult.Start
        assertEquals(PaceTarget(3000L, 30.0), start.target)
        assertSame(sampleDaily.route, start.route)
    }

    @Test
    fun holdingAndArrived_start() {
        val holding = decideAutoStart(3000L, 30, sampleDaily, WalkStatus.HOLDING)
        assertEquals(AutoStartResult.Start(sampleDaily.route, PaceTarget(3000L, 30.0)), holding)

        val arrived = decideAutoStart(3000L, 30, sampleDaily, WalkStatus.ARRIVED)
        assertEquals(AutoStartResult.Start(sampleDaily.route, PaceTarget(3000L, 30.0)), arrived)
    }

    @Test
    fun walkingOrPaused_rejectBusy() {
        assertEquals(
            AutoStartResult.Reject("BUSY"),
            decideAutoStart(3000L, 30, sampleDaily, WalkStatus.WALKING),
        )
        assertEquals(
            AutoStartResult.Reject("BUSY"),
            decideAutoStart(3000L, 30, sampleDaily, WalkStatus.PAUSED),
        )
    }

    @Test
    fun badArgs_rejectBadArgs() {
        val invalidPairs = listOf(
            null to 30,
            99L to 30,
            30001L to 30,
            3000L to null,
            3000L to 0,
            3000L to 601,
        )
        for ((steps, minutes) in invalidPairs) {
            assertEquals(
                "Expected BAD_ARGS for steps=$steps, minutes=$minutes",
                AutoStartResult.Reject("BAD_ARGS"),
                decideAutoStart(steps, minutes, sampleDaily, WalkStatus.IDLE),
            )
        }

        val boundaryPairs = listOf(
            100L to 1,
            30000L to 600,
        )
        for ((steps, minutes) in boundaryPairs) {
            assertEquals(
                "Expected Start for boundary steps=$steps, minutes=$minutes",
                AutoStartResult.Start(sampleDaily.route, PaceTarget(steps, minutes.toDouble())),
                decideAutoStart(steps, minutes, sampleDaily, WalkStatus.IDLE),
            )
        }
    }

    @Test
    fun noRoute_rejectNoRoute() {
        assertEquals(
            AutoStartResult.Reject("NO_ROUTE"),
            decideAutoStart(3000L, 30, null, WalkStatus.IDLE),
        )
    }

    @Test
    fun zeroLengthRoute_rejectNoRoute() {
        val point = LatLng(0.0330, 0.0654)
        val zeroRoute = Route(listOf(point, point))
        val zeroDaily = DailyRoute(
            waypoints = zeroRoute.points,
            route = zeroRoute,
            savedAtMillis = 1_764_400_000_000L,
        )
        assertEquals(
            AutoStartResult.Reject("NO_ROUTE"),
            decideAutoStart(3000L, 30, zeroDaily, WalkStatus.IDLE),
        )
        assertEquals(
            AutoStartResult.Reject("NO_ROUTE"),
            decideAutoStart(3000L, 30, zeroDaily, WalkStatus.WALKING),
        )
    }

    @Test
    fun order_badArgsBeforeNoRouteBeforeBusy() {
        assertEquals(
            AutoStartResult.Reject("BAD_ARGS"),
            decideAutoStart(null, null, null, WalkStatus.WALKING),
        )
        assertEquals(
            AutoStartResult.Reject("NO_ROUTE"),
            decideAutoStart(3000L, 30, null, WalkStatus.WALKING),
        )
    }
}
