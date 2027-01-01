package com.walkapp.walk

import android.content.Intent
import android.os.Looper
import android.os.PowerManager
import com.walkapp.AppGraph
import com.walkapp.geo.LatLng
import com.walkapp.ui.AutoWakeActivity
import com.walkapp.ui.MainActivity
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.util.ReflectionHelpers
import java.io.File
import java.time.Duration

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class AutoWalkCompletionTest {
    private val main = shadowOf(Looper.getMainLooper())
    private val repo = AppGraph.walkRepository

    private fun start(service: WalkService, run: String, id: Int) {
        val points = listOf(LatLng(0.0, 0.0), LatLng(0.001, 0.0))
        if (AppGraph.dailyRoute.load() == null) AppGraph.dailyRoute.save(points, points)
        val intent = Intent("com.walkapp.AUTO_START")
            .putExtra("run", run).putExtra("steps", 100L).putExtra("minutes", 1)
        service.onStartCommand(intent, 0, id)
        main.idle()
        assertEquals(WalkStatus.WALKING, repo.state.value.status)
    }

    @Test
    fun eachScheduledRunClosesItsOwnWindowAndServiceAndPreservesResult() {
        for (run in listOf("fixture-a", "fixture-b", "fixture-c")) {
            val window = Robolectric.buildActivity(AutoWakeActivity::class.java, Intent().putExtra("run", run)).setup()
            val controller = Robolectric.buildService(WalkService::class.java).create()
            val service = controller.get()
            start(service, run, 1)
            assertTrue(window.get().isFinishing)
            assertFalse(shadowOf(service).isForegroundStopped)
            main.idleFor(Duration.ofMinutes(3))
            assertEquals(WalkStatus.IDLE, repo.state.value.status)
            assertTrue(shadowOf(service).isForegroundStopped)
            assertTrue(shadowOf(service).notificationShouldRemoved)
            assertEquals(1, shadowOf(service).stopSelfResultId)
            assertFalse(ReflectionHelpers.getField<PowerManager.WakeLock>(service, "wakeLock").isHeld)
            controller.destroy()
            window.pause().stop().destroy()
            val events = File(service.filesDir, "auto_walk_log.jsonl").readLines()
                .map { JSONObject(it) }.filter { it.getString("run") == run }
            assertEquals(listOf("TRIGGERED", "STARTED", "ARRIVED"), events.map { it.getString("event") })
            assertTrue(events.last().getLong("steps") >= 100)
            assertTrue(events.last().has("elapsedMinutes"))
            assertNotNull(AppGraph.dailyRoute.load())
        }
    }

    @Test
    fun newRunSupersedesPendingCleanupAndTimeoutDoesNotCancelWrites() {
        val controller = Robolectric.buildService(WalkService::class.java).create()
        val service = controller.get()
        val gate = CompletableDeferred<Unit>()
        val writer = ReflectionHelpers.getField<CoroutineScope>(service, "writeScope").launch { gate.await() }
        start(service, "first", 1)
        repeat(180) {
            if (repo.state.value.status != WalkStatus.IDLE) main.idleFor(Duration.ofSeconds(1))
        }
        assertEquals(WalkStatus.IDLE, repo.state.value.status)
        assertFalse(shadowOf(service).isForegroundStopped)
        service.onStartCommand(Intent(WalkService.ACTION_AUTO_START).putExtra("run", "invalid"), 0, 2)
        main.idle()
        assertFalse(shadowOf(service).isStoppedBySelf)
        start(service, "second", 3)
        main.idleFor(Duration.ofSeconds(15))
        assertFalse(shadowOf(service).isForegroundStopped)
        assertEquals(WalkStatus.WALKING, repo.state.value.status)
        main.idleFor(Duration.ofMinutes(3))
        assertTrue(shadowOf(service).isForegroundStopped)
        assertEquals(3, shadowOf(service).stopSelfResultId)
        service.onStartCommand(Intent(WalkService.ACTION_PAUSE), 0, 4)
        assertEquals(4, shadowOf(service).stopSelfResultId)
        service.onStartCommand(Intent(WalkService.ACTION_RESUME), 0, 5)
        assertEquals(5, shadowOf(service).stopSelfResultId)
        assertTrue(writer.isActive)
        gate.complete(Unit)
        controller.destroy()
    }

    @Test
    fun directStartPreservesUserScreenAndManualHold() {
        val user = Robolectric.buildActivity(MainActivity::class.java).create()
        val controller = Robolectric.buildService(WalkService::class.java).create()
        val service = controller.get()
        start(service, "direct", 1)
        service.onStartCommand(Intent(WalkService.ACTION_PAUSE), 0, 2)
        service.onStartCommand(Intent(WalkService.ACTION_AUTO_START)
            .putExtra("run", "busy").putExtra("steps", 100L).putExtra("minutes", 1), 0, 3)
        main.idle()
        assertEquals(WalkStatus.PAUSED, repo.state.value.status)
        service.onStartCommand(Intent(WalkService.ACTION_RESUME), 0, 4)
        main.idleFor(Duration.ofMinutes(3))
        assertEquals(4, shadowOf(service).stopSelfResultId)
        assertFalse(user.get().isFinishing)
        controller.destroy()
        user.destroy()

        val fresh = Robolectric.buildActivity(MainActivity::class.java).create()
        assertFalse(fresh.get().isFinishing)
        val manual = Robolectric.buildService(WalkService::class.java).create()
        repo.pendingJump = LatLng(0.0, 0.0)
        manual.get().onStartCommand(Intent(WalkService.ACTION_JUMP), 0, 1)
        main.idleFor(Duration.ofSeconds(20))
        assertEquals(WalkStatus.HOLDING, repo.state.value.status)
        assertFalse(shadowOf(manual.get()).isForegroundStopped)
        manual.destroy()
        fresh.destroy()
    }

    @Test
    fun unmatchedWakeWindowExpiresWithoutLaunchingMain() {
        val window = Robolectric.buildActivity(AutoWakeActivity::class.java, Intent().putExtra("run", "a")).setup()
        AutoWakeActivity.serviceHandled("b")
        main.idle()
        assertFalse(window.get().isFinishing)
        main.idleFor(Duration.ofSeconds(33))
        assertTrue(window.get().isFinishing)
        assertNull(shadowOf(window.get()).nextStartedActivity)
        window.pause().stop().destroy()
    }

    @Test
    fun onlyValidCoordinatesTakeOverWalkingAndStayFixed() {
        val controller = Robolectric.buildService(WalkService::class.java).create()
        val service = controller.get()
        JumpSettings(service).allowAdb = true
        start(service, "fixture-jump", 1)
        val before = repo.state.value
        val jump = Intent(WalkService.ACTION_JUMP).putExtra("lat", 1.25).putExtra("lon", 181.0)
        service.onStartCommand(jump, 0, 2)
        assertEquals(before, repo.state.value)
        service.onStartCommand(jump.putExtra("lon", -2.5), 0, 3)
        main.idleFor(Duration.ofSeconds(5))
        assertEquals(WalkStatus.HOLDING, repo.state.value.status)
        assertEquals(LatLng(1.25, -2.5), repo.state.value.current)
        controller.destroy()
    }

    @Test fun returnIntentCompletesAfterBothLegsAndReleasesResources() {
        val points = listOf(LatLng(0.0, 0.0), LatLng(0.001, 0.0))
        AppGraph.dailyRoute.save(points, points)
        val controller = Robolectric.buildService(WalkService::class.java).create()
        val service = controller.get()
        service.onStartCommand(Intent("com.walkapp.AUTO_START")
            .putExtra("run", "round-trip").putExtra("returnSpeedTenths", 15), 0, 1)
        main.idleFor(Duration.ofSeconds(100))
        assertEquals(WalkStatus.WALKING, repo.state.value.status)
        assertTrue(repo.state.value.returningToStart)
        assertEquals(points + points.first(), repo.pendingRoute!!.points)
        main.idleFor(Duration.ofMinutes(3))
        assertEquals(WalkStatus.IDLE, repo.state.value.status)
        assertTrue(shadowOf(service).isForegroundStopped)
        assertTrue(shadowOf(service).notificationShouldRemoved)
        assertFalse(ReflectionHelpers.getField<PowerManager.WakeLock>(service, "wakeLock").isHeld)
        val events = File(service.filesDir, "auto_walk_log.jsonl").readLines()
            .map { JSONObject(it) }.filter { it.getString("run") == "round-trip" }
        assertEquals(listOf("TRIGGERED", "STARTED", "ARRIVED"), events.map { it.getString("event") })
        assertEquals(1.5, events[1].getDouble("returnSpeed"), 0.0)
        assertTrue(events.last().getLong("steps") > 0)
        assertEquals(points, AppGraph.dailyRoute.load()!!.route.points)
        controller.destroy()
    }

    @Test fun dailyHoldAcceptsNextRunAndManualStopReleasesWakeLock() {
        val points = listOf(LatLng(0.0, 0.0), LatLng(0.0002, 0.0))
        AppGraph.dailyRoute.save(points, points)
        val controller = Robolectric.buildService(WalkService::class.java).create()
        val service = controller.get()
        val request = Intent(WalkService.ACTION_AUTO_START)
            .putExtra("returnSpeedTenths", 15).putExtra("holdAtOrigin", true)
        for (day in 1..2) {
            val run = "hold-$day"
            service.onStartCommand(request.putExtra("run", run), 0, day)
            main.idle()
            assertEquals(WalkStatus.WALKING, repo.state.value.status)
            main.idleFor(Duration.ofMinutes(2))
            val held = repo.state.value
            assertEquals(WalkStatus.HOLDING, held.status)
            assertEquals(points.first(), held.current)
            assertTrue(notificationText(held, "維持位置").contains("維持模擬定位"))
            assertFalse(shadowOf(service).isForegroundStopped)
            assertTrue(ReflectionHelpers.getField<PowerManager.WakeLock>(service, "wakeLock").isHeld)
            val events = File(service.filesDir, "auto_walk_log.jsonl").readLines()
                .map { JSONObject(it) }.filter { it.getString("run") == run }
            assertEquals(listOf("TRIGGERED", "STARTED", "ARRIVED"), events.map { it.getString("event") })
            assertEquals(held.steps, events.last().getLong("steps"))
        }
        service.onStartCommand(Intent(WalkService.ACTION_STOP), 0, 3)
        main.idle()
        assertEquals(WalkStatus.IDLE, repo.state.value.status)
        assertFalse(ReflectionHelpers.getField<PowerManager.WakeLock>(service, "wakeLock").isHeld)
        controller.destroy()
    }
}
