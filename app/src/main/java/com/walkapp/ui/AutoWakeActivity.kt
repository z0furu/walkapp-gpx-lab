package com.walkapp.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import com.walkapp.walk.WalkService
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** A short-lived foreground window for the optional shell wake-up path only. */
class AutoWakeActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val run = intent.getStringExtra(WalkService.EXTRA_RUN)
        if (run.isNullOrBlank() || savedInstanceState != null) {
            finish()
            return
        }
        val delaySeconds = intent.getStringExtra("wakeDelay")?.toDoubleOrNull() ?: 2.0
        // If the shell disconnects between the two commands, leave no window behind.
        lifecycleScope.launch {
            withTimeoutOrNull(30_000L + (delaySeconds * 1000).toLong()) {
                handled.first { it == run }
            }
            finish()
        }
    }

    companion object {
        private val handled = MutableSharedFlow<String>(extraBufferCapacity = 1)

        internal fun serviceHandled(run: String) {
            handled.tryEmit(run)
        }
    }
}
