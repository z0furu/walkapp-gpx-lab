package org.routelab.manual.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.routelab.manual.geo.Favorite
import org.routelab.manual.geo.JumpHistoryEntry
import org.routelab.manual.geo.LatLng
import java.time.ZoneId

@Composable
fun JumpHistoryDialog(
    entries: List<JumpHistoryEntry>,
    favorites: List<Favorite>,
    current: LatLng?,
    onJump: (JumpHistoryEntry) -> Unit,
    onFavorite: (JumpHistoryEntry) -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit,
) {
    var confirmClear by remember { mutableStateOf(false) }
    val zone = ZoneId.systemDefault()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("瞬移歷史") },
        text = {
            if (entries.isEmpty()) {
                Text(JumpHistoryText.empty())
            } else {
                LazyColumn(modifier = Modifier.heightIn(max = 360.dp)) {
                    items(
                        items = entries,
                        key = { "${it.atMillis}_${it.point.lat}_${it.point.lon}" },
                    ) { entry ->
                        val timeText = JumpHistoryText.time(entry.atMillis, zone)
                        val baseSecondary = if (JumpHistoryText.favoriteName(entry, favorites) != null) {
                            "$timeText · ${FavoriteText.coords(entry.point)}"
                        } else {
                            timeText
                        }
                        val secondaryText = JumpDistanceText.fromCurrent(current, entry.point)
                            ?.let { "$baseSecondary · $it" } ?: baseSecondary
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onJump(entry) }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = JumpHistoryText.label(entry, favorites),
                                    style = MaterialTheme.typography.bodyLarge,
                                )
                                Text(
                                    text = secondaryText,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            TextButton(onClick = { onFavorite(entry) }) {
                                Text("☆")
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("關閉") }
        },
        dismissButton = if (entries.isNotEmpty()) {
            {
                TextButton(onClick = { confirmClear = true }) { Text("清除全部") }
            }
        } else {
            null
        },
    )

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            text = { Text(JumpHistoryText.confirmClear()) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmClear = false
                        onClear()
                    },
                ) { Text("清除") }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) { Text("取消") }
            },
        )
    }
}
