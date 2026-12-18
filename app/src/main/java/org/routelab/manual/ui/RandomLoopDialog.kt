package org.routelab.manual.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import org.routelab.manual.route.RandomLoop

/** 選繞圈半徑，按「產生」才回傳；整列都可以點。 */
@Composable
fun RandomLoopDialog(
    onConfirm: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    var radiusM by remember { mutableIntStateOf(RandomLoop.DEFAULT_RADIUS_M) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(RandomLoopText.TITLE) },
        text = {
            Column(Modifier.selectableGroup()) {
                Text(RandomLoopText.DESCRIPTION)
                RandomLoop.RADIUS_OPTIONS.forEach { m ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .selectable(
                                selected = radiusM == m,
                                role = Role.RadioButton,
                                onClick = { radiusM = m },
                            ),
                    ) {
                        RadioButton(selected = radiusM == m, onClick = null)
                        Text(RandomLoopText.radiusLabel(m))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(radiusM) }) { Text(RandomLoopText.CONFIRM) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(RandomLoopText.CANCEL) }
        },
    )
}
