package com.walkapp.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil

@Composable
internal fun MotionChart(reading: MotionReading) {
    val frequency = reading.hz?.let { String.format(Locale.US, "%.2f Hz", it) } ?: "—"
    Text("搖動估計  ${reading.cycles} 次　頻率  $frequency", style = MaterialTheme.typography.titleMedium)
    val points = reading.points
    val limit = ceil(points.maxOf { maxOf(abs(it.x), abs(it.y), abs(it.z)) }).toInt().coerceAtLeast(2)
    Text("三軸加速度變化 · 最多 4 秒 · ±$limit m/s²", style = MaterialTheme.typography.bodySmall)
    val grid = MaterialTheme.colorScheme.outlineVariant
    val colors = listOf(Color(0xFF4285DF), Color(0xFF169A78), Color(0xFFD87635))
    listOf("X", "Y", "Z").forEachIndexed { index, label ->
        androidx.compose.foundation.layout.Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Text("$label  ", color = colors[index])
            Canvas(Modifier.fillMaxWidth().height(32.dp)) {
                val center = size.height / 2
                drawLine(grid, androidx.compose.ui.geometry.Offset(0f, center), androidx.compose.ui.geometry.Offset(size.width, center))
                val path = Path()
                points.forEachIndexed { i, point ->
                    val x = size.width * (1f - (points.last().ms - point.ms) / 4000f)
                    val value = when (index) {
                        0 -> point.x
                        1 -> point.y
                        else -> point.z
                    }
                    val y = center - value / limit * center
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                drawPath(path, colors[index], style = Stroke(width = 1.5.dp.toPx()))
            }
        }
    }
    Text("一次來回算一次搖動，與步數分開。頻率取最近最多 4 次來回的平均，停下約 2 秒後顯示 —。", style = MaterialTheme.typography.bodySmall)
}
