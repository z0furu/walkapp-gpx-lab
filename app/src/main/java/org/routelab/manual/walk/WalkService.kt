package org.routelab.manual.walk

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.ServiceCompat
import org.routelab.manual.AppGraph
import org.routelab.manual.geo.coordsText
import org.routelab.manual.mock.MockLocationSink
import org.routelab.manual.route.Route
import org.routelab.manual.ui.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach

class WalkService : Service() {

    private val repo = AppGraph.walkRepository
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var controller: WalkController? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var observing = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        AppGraph.init(applicationContext)
        controller = WalkController(
            sink = MockLocationSink(applicationContext, baseAltitude = { AppGraph.altitude.baseMeters.value }),
            repo = repo,
            scope = scope,
        )
        ensureChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                val route = repo.pendingRoute
                if (route == null) {
                    if (repo.state.value.status == WalkStatus.IDLE) {
                        enterForeground(buildNotification(repo.state.value))
                        stopSelfResult(startId)
                    }
                    return START_NOT_STICKY
                }
                val target = if (repo.paceMode.value == PaceMode.TARGET) {
                    PaceTarget(repo.targetSteps.value, repo.targetMinutes.value.toDouble())
                } else {
                    null
                }
                runInForeground(walkingState(route, target?.steps)) {
                    controller?.start(route, target)
                }
            }
            ACTION_JUMP -> {
                val point = repo.pendingJump
                if (point == null) {
                    if (repo.state.value.status == WalkStatus.IDLE) {
                        enterForeground(buildNotification(repo.state.value))
                        stopSelf()
                    }
                    return START_NOT_STICKY
                }
                runInForeground(WalkState(status = WalkStatus.HOLDING, current = point, anchor = point)) {
                    controller?.hold(point)
                }
            }
            ACTION_PAUSE, ACTION_RESUME -> {
                if (repo.state.value.status == WalkStatus.IDLE) {
                    stopSelfResult(startId)
                } else if (intent.action == ACTION_PAUSE) {
                    controller?.pause()
                } else {
                    controller?.resume()
                }
            }
            ACTION_STOP -> {
                controller?.stop()
                releaseWakeLock()
                stopSelf()
            }
        }
        return START_NOT_STICKY
    }

    /** 先顯示前景通知並保持喚醒，再開始走路或維持位置，最後開始監看狀態。 */
    private fun runInForeground(initial: WalkState, begin: () -> Unit) {
        enterForeground(buildNotification(initial))
        acquireWakeLock()
        begin()
        observeState()
    }

    private fun walkingState(route: Route, targetSteps: Long?) = WalkState(
        status = WalkStatus.WALKING,
        total = route.totalLength,
        remaining = route.totalLength,
        targetSteps = targetSteps,
    )

    private fun observeState() {
        if (observing) return
        observing = true
        repo.state.onEach { state ->
            if (state.status == WalkStatus.IDLE) {
                releaseWakeLock()
                stopSelf()
            } else {
                getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, buildNotification(state))
            }
        }.launchIn(scope)
    }

    @SuppressLint("WakelockTimeout")
    private fun acquireWakeLock() {
        val wl = wakeLock ?: getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, WAKE_LOCK_TAG)
            .apply { setReferenceCounted(false) }
            .also { wakeLock = it }
        if (!wl.isHeld) wl.acquire()
    }

    private fun releaseWakeLock() {
        wakeLock?.let { if (it.isHeld) it.release() }
    }

    private fun enterForeground(notification: Notification) {
        val type = if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION else 0
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, type)
    }

    private fun ensureChannel() {
        val nm = getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "行走模擬", NotificationManager.IMPORTANCE_LOW),
            )
        }
    }

    private fun buildNotification(state: WalkState): Notification {
        val label = when (state.status) {
            WalkStatus.PAUSED -> "已暫停"
            WalkStatus.ARRIVED -> "已到達"
            WalkStatus.HOLDING -> "維持位置"
            else -> "行走中"
        }
        val text = notificationText(state, label)
        val builder = Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setContentTitle("WalkApp GPX Lab")
            .setContentText(text)
            .setOngoing(true)
            .setContentIntent(
                PendingIntent.getActivity(
                    this,
                    0,
                    Intent(this, MainActivity::class.java).addFlags(
                        Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP,
                    ),
                    PendingIntent.FLAG_IMMUTABLE,
                ),
            )
        if (state.status == WalkStatus.PAUSED) {
            builder.addAction(action("繼續", ACTION_RESUME))
        } else if (state.status == WalkStatus.WALKING) {
            builder.addAction(action("暫停", ACTION_PAUSE))
        }
        builder.addAction(action("停止", ACTION_STOP))
        return builder.build()
    }

    @Suppress("DEPRECATION")
    private fun action(title: String, act: String): Notification.Action {
        val pi = PendingIntent.getService(
            this, act.hashCode(), Intent(this, WalkService::class.java).setAction(act),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return Notification.Action.Builder(0, title, pi).build()
    }

    override fun onDestroy() {
        controller?.stop()
        releaseWakeLock()
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        const val ACTION_START = "org.routelab.manual.START"
        const val ACTION_JUMP = "org.routelab.manual.JUMP"
        const val ACTION_PAUSE = "org.routelab.manual.PAUSE"
        const val ACTION_RESUME = "org.routelab.manual.RESUME"
        const val ACTION_STOP = "org.routelab.manual.STOP"
        private const val CHANNEL_ID = "walk"
        private const val NOTIFICATION_ID = 1
        private const val WAKE_LOCK_TAG = "WalkApp GPX Lab:walk"
    }
}

internal fun notificationText(state: WalkState, label: String): String {
    val body = when {
        state.status == WalkStatus.HOLDING && state.anchor != null ->
            "$label · ${state.anchor.coordsText()}"
        state.targetSteps != null ->
            "$label · 這趟 ${state.steps} / ${state.targetSteps} 步"
        else ->
            "$label · 剩 ${state.remaining.toInt()} m"
    }
    return body
}
