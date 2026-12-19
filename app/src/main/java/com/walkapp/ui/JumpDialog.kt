package com.walkapp.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.walkapp.geo.CoordinateParser
import com.walkapp.geo.LatLng
import com.walkapp.geo.Place
import com.walkapp.walk.JumpSettings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

@Composable
fun JumpDialog(
    current: LatLng?,
    search: suspend (String) -> List<Place>,
    onJump: (LatLng) -> Unit,
    onPick: (Place) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val settings = remember(context) { JumpSettings(context) }
    var allowAdb by remember(settings) { mutableStateOf(settings.allowAdb) }
    var input by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<Place>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var searchJob by remember { mutableStateOf<Job?>(null) }
    var searchSeq by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    val parsed = CoordinateParser.parse(input)

    fun runSearch() {
        val query = input.trim()
        if (query.isEmpty()) return
        searchJob?.cancel()
        val seq = ++searchSeq
        loading = true
        message = null
        searchJob = scope.launch {
            try {
                val found = search(query)
                if (seq == searchSeq) {
                    results = found
                    message = if (found.isEmpty()) PlaceSearchText.NO_RESULT else null
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                if (seq == searchSeq) {
                    results = emptyList()
                    message = PlaceSearchText.FAILED
                }
            } finally {
                if (seq == searchSeq) {
                    loading = false
                }
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(PlaceSearchText.TITLE) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ListItem(
                    headlineContent = { Text("允許 adb 指定座標") },
                    supportingContent = { Text("立即生效。可直接取代行程，影響其他 App 的定位。") },
                    trailingContent = {
                        Switch(checked = allowAdb, onCheckedChange = {
                            settings.allowAdb = it
                            allowAdb = it
                        })
                    },
                )
                OutlinedTextField(
                    value = input,
                    onValueChange = {
                        input = it
                        message = null
                    },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("座標或地名") },
                    placeholder = { Text("台北 101 或 25.0330, 121.5654") },
                    supportingText = { Text(PlaceSearchText.HINT) },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(
                        onSearch = {
                            if (parsed != null) {
                                onJump(parsed)
                            } else {
                                runSearch()
                            }
                        },
                    ),
                )
                if (loading) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator()
                    }
                }
                message?.let { msg ->
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (results.isNotEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 280.dp)
                            .verticalScroll(rememberScrollState()),
                    ) {
                        results.forEach { place ->
                            ListItem(
                                headlineContent = { Text(place.name) },
                                supportingContent = {
                                    Text(
                                        text = PlaceSearchText.subtitle(place, current),
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                },
                                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                                modifier = Modifier.clickable { onPick(place) },
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (parsed != null) {
                TextButton(onClick = { onJump(parsed) }) { Text("跳到這裡") }
            } else {
                TextButton(
                    onClick = ::runSearch,
                    enabled = input.isNotBlank() && !loading,
                ) { Text("搜尋") }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )
}
