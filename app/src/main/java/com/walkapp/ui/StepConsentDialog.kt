package com.walkapp.ui

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable

@Composable
internal fun StepConsentDialog(onCancel: () -> Unit, onContinue: () -> Unit) {
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text("要將模擬步數寫入 Health Connect 嗎？") },
        text = {
            Text(
                "授權後，手動和排程行程都會寫入模擬步數，並標為手機自動記錄，可能影響健康統計。" +
                    "建議只用測試帳戶。下一步若拒絕授權，仍會開始模擬行走。可在 Health Connect 撤銷授權。",
            )
        },
        confirmButton = { TextButton(onClick = onContinue) { Text("前往系統授權") } },
        dismissButton = { TextButton(onClick = onCancel) { Text("取消行程") } },
    )
}
