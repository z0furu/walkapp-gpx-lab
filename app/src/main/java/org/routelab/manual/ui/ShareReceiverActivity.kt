package org.routelab.manual.ui

import android.app.Activity
import android.content.Intent
import android.os.Bundle

/**
 * Trampoline for geo: links and text shares. Forwards the intent into the existing
 * WalkApp GPX Lab task (or starts it) instead of stacking a new MainActivity on the caller's task.
 */
class ShareReceiverActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val forward = Intent(this, MainActivity::class.java).apply {
            action = intent.action
            setDataAndType(intent.data, intent.type)
            intent.extras?.let(::putExtras)
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP,
            )
        }
        startActivity(forward)
        finish()
    }
}
