package com.walkapp.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

internal data class StepSample(val counter: Long, val simulated: Long) {
    fun since(start: StepSample, previous: StepSample?): StepSample? {
        if (counter < start.counter || simulated < start.simulated) return null
        val delta = StepSample(counter - start.counter, simulated - start.simulated)
        if (previous != null && (delta.counter < previous.counter || delta.simulated < previous.simulated)) return null
        return delta
    }
}

@Composable
internal fun StepMonitorButton(simulated: Long) {
    var open by remember { mutableStateOf(false) }
    TextButton(onClick = { open = true }) { Text("手機計步測試") }
    if (open) StepMonitorDialog(simulated) { open = false }
}

@Composable
private fun StepMonitorDialog(simulated: Long, close: () -> Unit) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val manager = remember(context) { context.getSystemService(Context.SENSOR_SERVICE) as SensorManager }
    val sensor = remember(manager) { manager.getDefaultSensor(Sensor.TYPE_STEP_COUNTER) }
    val accelerometer = remember(manager) { manager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) }
    var analysis by remember { mutableStateOf(MotionAnalysis()) }
    var motion by remember { mutableStateOf<MotionReading?>(null) }
    var unavailable by remember { mutableStateOf(accelerometer == null) }
    val latestSimulation by rememberUpdatedState(simulated)
    var running by remember { mutableStateOf(false) }
    var start by remember { mutableStateOf<StepSample?>(null) }
    var counter by remember { mutableStateOf(0L) }
    var result by remember { mutableStateOf<StepSample?>(null) }
    var status by remember { mutableStateOf("開始後請允許身體活動權限。") }

    fun stop(message: String) {
        if (motion != null) motion = analysis.snapshot()
        running = false
        status = message
    }

    fun begin() {
        analysis = MotionAnalysis()
        motion = null
        unavailable = accelerometer == null
        start = null
        result = null
        status = "等待首次讀值，請先保持手機靜止。"
        running = true
    }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        if (it) begin() else stop("未取得身體活動權限，可到系統設定允許後再試。")
    }

    if (running && sensor != null) {
        DisposableEffect(manager, sensor, lifecycle) {
            val listener = object : SensorEventListener {
                override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
                override fun onSensorChanged(event: SensorEvent) {
                    if (!running) return
                    if (event.sensor.type == Sensor.TYPE_ACCELEROMETER) {
                        if (start != null) {
                            analysis.add(event.timestamp / 1_000_000, event.values)?.let { motion = it }
                        }
                        return
                    }
                    if (event.sensor.type != Sensor.TYPE_STEP_COUNTER) return
                    val value = event.values.firstOrNull() ?: return
                    if (!value.isFinite() || value < 0) return
                    counter = value.toLong()
                    if (start == null) {
                        start = StepSample(counter, latestSimulation)
                        status = "測試中。停止晃動後請等讀值穩定再結束，回報可能延遲約 10 秒。"
                    }
                }
            }
            val observer = LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_STOP) {
                    manager.unregisterListener(listener)
                    stop("畫面已離開，測試已停止。")
                }
            }
            lifecycle.addObserver(observer)
            try {
                if (!manager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_NORMAL)) {
                    stop("無法啟動計步器，請稍後再試。")
                } else if (accelerometer != null) {
                    unavailable = try {
                        !manager.registerListener(listener, accelerometer, 20_000)
                    } catch (_: SecurityException) {
                        true
                    }
                }
            } catch (_: SecurityException) {
                stop("無法讀取計步器，請檢查身體活動權限。")
            }
            onDispose {
                lifecycle.removeObserver(observer)
                manager.unregisterListener(listener)
            }
        }
        LaunchedEffect(counter, simulated, start) {
            val baseline = start ?: return@LaunchedEffect
            val delta = StepSample(counter, simulated).since(baseline, result)
            if (delta == null) stop("計步器或模擬行程已重設，請重新測試。")
            else result = delta
        }
    }

    AlertDialog(
        onDismissRequest = close,
        title = { Text("手機計步測試") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("手機感測  ${result?.counter?.let { "$it 步" } ?: "—"}", style = MaterialTheme.typography.titleLarge)
                Text("模擬估算  ${result?.simulated?.let { "$it 步" } ?: "—"}", style = MaterialTheme.typography.titleLarge)
                when {
                    unavailable -> Text("無法使用加速度感測器，無搖動分析。")
                    motion != null -> MotionChart(requireNotNull(motion))
                    else -> Text("等待三軸加速度讀值，開始時請保持手機靜止。")
                }
                Text(if (sensor == null) "此裝置未提供系統計步器。" else status)
                Text("從首次讀值起比較新增步數。手機可能把晃動算成步數。模擬值來自行程估算，未產生估算時為 0。")
                Text("請保持畫面開啟。關閉即清除結果，測試不會寫入 Health Connect。")
            }
        },
        confirmButton = {
            TextButton(enabled = sensor != null, onClick = {
                when {
                    running -> stop(if (start == null) "已停止，尚未收到讀值。" else "測試已停止。")
                    Build.VERSION.SDK_INT >= 29 &&
                        context.checkSelfPermission(Manifest.permission.ACTIVITY_RECOGNITION) != PackageManager.PERMISSION_GRANTED ->
                        permission.launch(Manifest.permission.ACTIVITY_RECOGNITION)
                    else -> begin()
                }
            }) { Text(if (running) "停止測試" else "開始測試") }
        },
        dismissButton = { TextButton(onClick = close) { Text("關閉") } },
    )
}
