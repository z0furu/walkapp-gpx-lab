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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import org.routelab.manual.route.SavedRoute
import org.routelab.manual.route.SavedRoutesStore

@Composable
fun SaveRouteDialog(
    meters: Double,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(RouteLibraryText.SAVE_BUTTON) },
        text = {
            OutlinedTextField(
                value = name,
                // 貼上太長的名稱時截斷，而不是整段忽略。
                onValueChange = { name = it.take(SavedRoutesStore.MAX_NAME) },
                singleLine = true,
                label = { Text("名稱（可留空）") },
                placeholder = { Text(SavedRoutesStore.defaultName(meters)) },
            )
        },
        confirmButton = {
            TextButton(onClick = { onSave(name) }) { Text("儲存") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )
}

@Composable
fun SavedRoutesDialog(
    routes: List<SavedRoute>,
    onLoad: (SavedRoute) -> Unit,
    onDelete: (SavedRoute) -> Unit,
    onDismiss: () -> Unit,
) {
    var pendingDelete by remember { mutableStateOf<SavedRoute?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(RouteLibraryText.LIBRARY_BUTTON) },
        text = {
            if (routes.isEmpty()) {
                Text(RouteLibraryText.empty())
            } else {
                LazyColumn(modifier = Modifier.heightIn(max = 360.dp)) {
                    items(routes, key = { it.id }) { saved ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onLoad(saved) }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = saved.name,
                                    style = MaterialTheme.typography.bodyLarge,
                                )
                                Text(
                                    text = RouteLibraryText.subtitle(saved.route.totalLength, saved.waypoints.size),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                TextButton(onClick = { onLoad(saved.reversedForLoad()) }) {
                                    Text("反向載入")
                                }
                            }
                            TextButton(onClick = { pendingDelete = saved }) {
                                Text("刪除")
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("關閉") }
        },
    )

    pendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            text = { Text(RouteLibraryText.confirmDelete(target.name)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingDelete = null
                        onDelete(target)
                    },
                    modifier = Modifier.testTag(RouteLibraryTags.CONFIRM_DELETE),
                ) { Text("刪除") }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text("取消") }
            },
        )
    }
}

/** 畫面測試用來找元件的 tag。 */
internal object RouteLibraryTags {
    const val CONFIRM_DELETE = "route_library_confirm_delete"
}
