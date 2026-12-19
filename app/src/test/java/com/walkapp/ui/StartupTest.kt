package com.walkapp.ui

import android.content.Intent
import android.content.pm.PackageManager
import com.walkapp.AppGraph
import com.walkapp.walk.WalkService
import com.walkapp.walk.WalkStatus
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import java.io.File

@RunWith(RobolectricTestRunner::class)
class StartupTest {
    @Test
    fun freshLaunchHasNoRouteGrantOrService() {
        // Stop at onCreate, before attaching a map or requesting any live fixes.
        val controller = Robolectric.buildActivity(MainActivity::class.java).create()
        val activity = controller.get()
        assertEquals(PackageManager.PERMISSION_DENIED, activity.checkSelfPermission("android.permission.health.WRITE_STEPS"))
        assertNull(AppGraph.dailyRoute.load())
        assertEquals(WalkStatus.IDLE, AppGraph.walkRepository.state.value.status)
        assertNull(shadowOf(activity.application).nextStartedService)
        assertFalse(File(activity.filesDir, "auto_walk_log.jsonl").exists())
        controller.destroy()
    }

    @Test
    fun shellRequestWithoutSavedRouteIsRejected() {
        val controller = Robolectric.buildService(WalkService::class.java).create()
        val service = controller.get()
        val request = Intent("com.walkapp.AUTO_START").putExtra("steps", 100L)
            .putExtra("minutes", 1).putExtra("run", "synthetic")
        service.onStartCommand(request, 0, 1)
        val log = File(service.filesDir, "auto_walk_log.jsonl").readText()
        assertTrue(log.contains("NO_ROUTE"))
        assertFalse(log.contains("STARTED"))
        assertEquals(WalkStatus.IDLE, AppGraph.walkRepository.state.value.status)
        controller.destroy()
    }

    @Test
    fun emptyManualStartAcknowledgesForegroundAndStopsOnlyThisRequest() {
        val controller = Robolectric.buildService(WalkService::class.java).create()
        val service = controller.get()
        service.onStartCommand(Intent(WalkService.ACTION_START), 0, 17)
        assertNotNull(shadowOf(service).lastForegroundNotification)
        assertEquals(17, shadowOf(service).stopSelfResultId)
        assertEquals(WalkStatus.IDLE, AppGraph.walkRepository.state.value.status)
        controller.destroy()
    }

    @Test
    fun coordinatesInExternalExtrasCannotMoveTheDeviceByDefault() {
        val controller = Robolectric.buildService(WalkService::class.java).create()
        val request = Intent(WalkService.ACTION_JUMP).putExtra("lat", 0.0).putExtra("lon", 0.0)
        controller.get().onStartCommand(request, 0, 1)
        assertEquals(WalkStatus.IDLE, AppGraph.walkRepository.state.value.status)
        controller.destroy()
    }

    @Test
    fun invalidCoordinatesLeavePendingJumpForManualRequest() {
        val controller = Robolectric.buildService(WalkService::class.java).create()
        val service = controller.get()
        com.walkapp.walk.JumpSettings(service).allowAdb = true
        val repo = AppGraph.walkRepository
        val pending = com.walkapp.geo.LatLng(0.0, 0.0)
        repo.pendingJump = pending
        service.onStartCommand(Intent(WalkService.ACTION_JUMP).putExtra("lat", 0.0), 0, 7)
        assertEquals(WalkStatus.IDLE, repo.state.value.status)
        assertNotNull(shadowOf(service).lastForegroundNotification)
        assertEquals(7, shadowOf(service).stopSelfResultId)
        assertEquals(pending, repo.pendingJump)
        service.onStartCommand(Intent(WalkService.ACTION_JUMP), 0, 8)
        assertEquals(pending, repo.state.value.anchor)
        assertNull(repo.pendingJump)
        controller.destroy()
    }
}
