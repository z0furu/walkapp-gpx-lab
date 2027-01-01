package com.walkapp.walk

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
import android.util.Log
import androidx.core.app.ServiceCompat
import com.walkapp.AppGraph
import com.walkapp.auto.AutoRunReporter
import com.walkapp.auto.AutoStartResult
import com.walkapp.auto.AutoWalkLog
import com.walkapp.auto.decideAutoStart
import com.walkapp.geo.coordsText
import com.walkapp.mock.MockLocationSink
import com.walkapp.route.Route
import com.walkapp.steps.HealthConnectStepsSink
import com.walkapp.steps.HealthConnectSupport
import com.walkapp.steps.StepsWriter
import com.walkapp.ui.AutoWakeActivity
import com.walkapp.ui.MainActivity
import kotlinx.coroutines.Job
import kotlinx.coroutines.job
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import java.io.File
import java.time.ZoneId

class WalkService : Service() {

    private val repo = AppGraph.walkRepository
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val writeScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var controller: WalkController? = null
    private lateinit var reporter: AutoRunReporter
    private var wakeLock: PowerManager.WakeLock? = null
    private var latestStartId = 0
    private var finishingRun: Job? = null
    private var observing = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        AppGraph.init(applicationContext)
        val autoLog = AutoWalkLog(File(filesDir, "auto_walk_log.jsonl"))
        reporter = AutoRunReporter(autoLog)
        val zone = ZoneId.systemDefault()
        val stepsWriter = HealthConnectSupport.clientOrNull(applicationContext)?.let { client ->
            StepsWriter(
                sink = HealthConnectStepsSink(client, zone),
                store = AppGraph.dailySteps,
                zone = zone,
                onWarning = { repo.stepsWarning.value = it },
            )
        }
        controller = WalkController(
            sink = MockLocationSink(applicationContext, baseAltitude = { AppGraph.altitude.baseMeters.value }),
            repo = repo,
            scope = scope,
            stepsWriter = stepsWriter,
            writeScope = writeScope,
            zone = zone,
        )
        ensureChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        latestStartId = startId
        when (intent?.action) {
            ACTION_START -> {
                val route = repo.pendingRoute
                if (route == null) {
                    if (repo.state.value.status == WalkStatus.IDLE && finishingRun?.isActive != true) {
                        enterForeground(buildNotification(repo.state.value))
                        stopSelfResult(startId)
                    }
                    return START_NOT_STICKY
                }
                stopAutoRunReport()
                val target = if (repo.paceMode.value == PaceMode.TARGET) {
                    PaceTarget(repo.targetSteps.value, repo.targetMinutes.value.toDouble())
                } else {
                    null
                }
                runInForeground(walkingState(route, target?.steps)) {
                    controller?.start(route, target)
                }
            }
            ACTION_AUTO_START -> {
                val steps = if (intent.hasExtra(EXTRA_STEPS)) intent.getLongExtra(EXTRA_STEPS, 0L) else null
                val minutes = if (intent.hasExtra(EXTRA_MINUTES)) intent.getIntExtra(EXTRA_MINUTES, 0) else null
                val returnSpeed = if (intent.hasExtra(EXTRA_RETURN_SPEED)) {
                    intent.getIntExtra(EXTRA_RETURN_SPEED, 0)
                } else null
                val holdAtOrigin = intent.getBooleanExtra(EXTRA_HOLD_AT_ORIGIN, false) && returnSpeed != null
                val run = intent.getStringExtra(EXTRA_RUN)?.takeIf { it.isNotBlank() }
                    ?: "app-${System.currentTimeMillis()}"
                reporter.triggered(run, steps, minutes)
                when (val result = decideAutoStart(steps, minutes, AppGraph.dailyRoute.load(), repo.state.value.status, returnSpeed)) {
                    is AutoStartResult.Reject -> {
                        reporter.rejected(run, result.reason)
                        if (repo.state.value.status == WalkStatus.IDLE && finishingRun?.isActive != true) {
                            enterForeground(buildNotification(repo.state.value))
                            stopSelf()
                        }
                    }
                    is AutoStartResult.Start -> {
                        val route = result.route
                        val target = result.target
                        repo.pendingRoute = route
                        repo.stepsWarning.value = null
                        reporter.started(run, route.totalLength, target?.steps, target?.minutes?.toInt(), result.returnSpeed)
                        runInForeground(walkingState(route, target?.steps)) {
                            controller?.start(
                                route = route,
                                target = target,
                                returnSpeed = result.returnSpeed,
                                holdAtOrigin = holdAtOrigin,
                                onAutoArrived = if (holdAtOrigin) reporter::arrived else ::finishAutoRun,
                            )
                        }
                    }
                }
                AutoWakeActivity.serviceHandled(run)
            }
            ACTION_JUMP -> {
                val fromAdb = intent.hasJumpCoordinates() && JumpSettings(this).allowAdb
                val point = if (fromAdb) {
                    intent.jumpCoordinates().also {
                        if (it == null) Log.w("WalkService", "Ignoring invalid JUMP coordinates")
                    }
                } else {
                    repo.pendingJump.also { repo.pendingJump = null }
                }
                if (point == null) {
                    if (repo.state.value.status == WalkStatus.IDLE && finishingRun?.isActive != true) {
                        enterForeground(buildNotification(repo.state.value))
                        stopSelfResult(startId)
                    }
                    return START_NOT_STICKY
                }
                stopAutoRunReport()
                runInForeground(WalkState(status = WalkStatus.HOLDING, current = point, anchor = point)) {
                    controller?.hold(point, fixed = fromAdb)
                }
            }
            ACTION_PAUSE, ACTION_RESUME -> {
                // A queued notification tap may have prevented stopSelfResult
                // from stopping us, or recreated the service after completion.
                if (repo.state.value.status == WalkStatus.IDLE) {
                    if (finishingRun?.isActive != true) stopSelfResult(startId)
                } else if (intent.action == ACTION_PAUSE) {
                    controller?.pause()
                } else {
                    controller?.resume()
                }
            }
            ACTION_STOP -> {
                stopAutoRunReport()
                controller?.stop()
                releaseWakeLock()
                stopSelf()
            }
        }
        return START_NOT_STICKY
    }

    /** 先顯示前景通知並保持喚醒，再開始走路或維持位置，最後開始監看狀態。 */
    private fun runInForeground(initial: WalkState, begin: () -> Unit) {
        // A new walk or manual jump owns the service from here on.
        finishingRun?.cancel()
        finishingRun = null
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

    /** 若有自動走路正在記錄，先記下它被中止。 */
    private fun stopAutoRunReport() {
        if (reporter.active) reporter.stopped(repo.state.value.steps)
    }

    private fun finishAutoRun(steps: Long) {
        reporter.arrived(steps)
        // The controller has flushed the last segment. Keep foreground priority
        // briefly while the independent writer drains, without cancelling it.
        val writes = writeScope.coroutineContext.job.children.toList()
        if (writes.isNotEmpty()) {
            val notification = Notification.Builder(this, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_menu_mylocation)
                .setContentTitle("WalkApp")
                .setContentText("已到達 · 收尾中 · $steps 步")
                .setOngoing(true)
                .build()
            getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, notification)
        }
        finishingRun = scope.launch {
            if (withTimeoutOrNull(10_000L) { writes.joinAll() } == null) {
                android.util.Log.w("WalkService", "Final step writes still pending")
            }
            if (repo.state.value.status != WalkStatus.IDLE) return@launch
            releaseWakeLock()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelfResult(latestStartId)
        }
    }

    private fun observeState() {
        if (observing) return
        observing = true
        repo.state.onEach { state ->
            state.error?.let { reporter.error(it) }
            if (state.status == WalkStatus.IDLE) {
                if (finishingRun != null) return@onEach
                releaseWakeLock()
                stopSelf()
            } else {
                getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, buildNotification(state))
            }
        }.launchIn(scope)
        repo.stepsWarning
            .drop(1)
            .onEach { warning ->
                if (warning != null) reporter.stepsWarning(warning)
            }
            .launchIn(scope)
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
        val text = notificationText(state, label, auto = reporter.active)
        val builder = Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setContentTitle("WalkApp")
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
        const val ACTION_START = "com.walkapp.START"
        const val ACTION_AUTO_START = "com.walkapp.AUTO_START"
        const val ACTION_JUMP = "com.walkapp.JUMP"
        const val ACTION_PAUSE = "com.walkapp.PAUSE"
        const val ACTION_RESUME = "com.walkapp.RESUME"
        const val ACTION_STOP = "com.walkapp.STOP"
        const val EXTRA_HOLD_AT_ORIGIN = "holdAtOrigin"
        const val EXTRA_RETURN_SPEED = "returnSpeedTenths"
        const val EXTRA_STEPS = "steps"
        const val EXTRA_MINUTES = "minutes"
        const val EXTRA_RUN = "run"
        private const val CHANNEL_ID = "walk"
        private const val NOTIFICATION_ID = 1
        private const val WAKE_LOCK_TAG = "WalkApp:walk"
    }
}

internal fun notificationText(state: WalkState, label: String, auto: Boolean = false): String {
    val body = when {
        state.holdingAtOrigin -> "已回到起點 · 維持模擬定位 · ${state.steps} 步"
        state.status == WalkStatus.HOLDING && state.anchor != null ->
            "$label · ${state.anchor.coordsText()}"
        state.targetSteps != null ->
            "$label · 這趟 ${state.steps} / ${state.targetSteps} 步"
        else ->
            "$label · 剩 ${state.remaining.toInt()} m"
    }
    val prefix = if (auto && (state.status == WalkStatus.WALKING || state.status == WalkStatus.PAUSED)) {
        "自動 · "
    } else {
        ""
    }
    return prefix + body
}
