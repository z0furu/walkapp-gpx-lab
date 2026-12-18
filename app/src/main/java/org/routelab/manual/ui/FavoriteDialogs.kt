package org.routelab.manual.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.ui.unit.dp
import org.routelab.manual.geo.Favorite
import org.routelab.manual.geo.FavoritesStore
import org.routelab.manual.geo.LatLng

@Composable
fun AddFavoriteDialog(
    point: LatLng,
    initialName: String = "",
    onSave: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by remember(point, initialName) { mutableStateOf(initialName) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("加入收藏") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(FavoriteText.coords(point))
                OutlinedTextField(
                    value = name,
                    onValueChange = { if (it.length <= FavoritesStore.MAX_NAME) name = it },
                    singleLine = true,
                    label = { Text("名稱（可留空）") },
                    placeholder = { Text(FavoriteText.defaultName(point)) },
                )
            }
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
fun FavoritesDialog(
    favorites: List<Favorite>,
    current: LatLng?,
    onJump: (Favorite) -> Unit,
    onDelete: (Favorite) -> Unit,
    onDismiss: () -> Unit,
) {
    var pendingDelete by remember { mutableStateOf<Favorite?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("收藏位置") },
        text = {
            if (favorites.isEmpty()) {
                Text(FavoriteText.empty())
            } else {
                LazyColumn(modifier = Modifier.heightIn(max = 360.dp)) {
                    items(favorites, key = { it.id }) { fav ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onJump(fav) }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = fav.name,
                                    style = MaterialTheme.typography.bodyLarge,
                                )
                                val coords = FavoriteText.coords(fav.point)
                                val subtitle = JumpDistanceText.fromCurrent(current, fav.point)
                                    ?.let { "$coords · $it" } ?: coords
                                Text(
                                    text = subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            TextButton(onClick = { pendingDelete = fav }) {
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
            text = { Text(FavoriteText.confirmDelete(target.name)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingDelete = null
                        onDelete(target)
                    },
                ) { Text("刪除") }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text("取消") }
            },
        )
    }
}
