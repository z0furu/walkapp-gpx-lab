package org.routelab.manual.ui

import android.content.Intent
import android.net.Uri
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class ShareReceiverActivityTest {
    private val flags = Intent.FLAG_ACTIVITY_NEW_TASK or
        Intent.FLAG_ACTIVITY_CLEAR_TOP or
        Intent.FLAG_ACTIVITY_SINGLE_TOP

    @Test
    fun forwardsGeoViewToMainActivity() {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("geo:25.0339,121.5645"))
        val activity = Robolectric.buildActivity(ShareReceiverActivity::class.java, intent).create().get()
        val started = shadowOf(activity).nextStartedActivity
        assertEquals(MainActivity::class.java.name, started.component?.className)
        assertEquals(Intent.ACTION_VIEW, started.action)
        assertEquals("geo:25.0339,121.5645", started.dataString)
        assertEquals(flags, started.flags and flags)
        assertTrue(activity.isFinishing)
    }

    @Test
    fun forwardsSendTextToMainActivity() {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, "25.0339,121.5645")
        }
        val activity = Robolectric.buildActivity(ShareReceiverActivity::class.java, intent).create().get()
        val started = shadowOf(activity).nextStartedActivity
        assertEquals(MainActivity::class.java.name, started.component?.className)
        assertEquals(Intent.ACTION_SEND, started.action)
        assertEquals("text/plain", started.type)
        assertEquals("25.0339,121.5645", started.getStringExtra(Intent.EXTRA_TEXT))
        assertEquals(flags, started.flags and flags)
        assertTrue(activity.isFinishing)
    }
}
