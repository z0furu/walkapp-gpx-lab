package org.routelab.manual.ui

import android.content.Intent
import android.provider.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext

@Composable
fun MockSetupDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("需要設定模擬位置") },
        text = { Text("請前往「設定 → 開發人員選項 → 選取模擬位置應用程式 → WalkApp GPX Lab」。模擬位置可能影響其他 App。測試後按「停止」，再將模擬位置應用程式設回「無」或原選項。") },
        confirmButton = {
            TextButton(onClick = {
                runCatching {
                    context.startActivity(
                        Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    )
                }
                onDismiss()
            }) { Text("前往開發人員選項") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("關閉") } },
    )
}
