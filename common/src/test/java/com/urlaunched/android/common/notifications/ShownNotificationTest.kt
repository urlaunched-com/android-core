package com.urlaunched.android.common.notifications

import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import androidx.core.app.NotificationCompat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class ShownNotificationTest {
    private val application: Application = RuntimeEnvironment.getApplication()
    private val notificationManager = application.getSystemService(NotificationManager::class.java)

    @Before
    fun setUp() {
        val channel = NotificationChannelConfig("messages", "Messages", NotificationManager.IMPORTANCE_HIGH)
        NotificationHelper.createChannels(application, listOf(channel))
    }

    @Test
    fun `notification has the text, hides it on the lock screen and disappears on a tap`() {
        val notification = showNotification(id = 1)

        assertEquals("Title", notification.extras.getString(Notification.EXTRA_TITLE))
        assertEquals("Text", notification.extras.getString(Notification.EXTRA_TEXT))
        assertEquals("Text", notification.extras.getString(Notification.EXTRA_BIG_TEXT))
        assertEquals("messages", notification.channelId)
        assertEquals(NotificationCompat.VISIBILITY_PRIVATE, notification.visibility)
        assertTrue(notification.flags and Notification.FLAG_AUTO_CANCEL != 0)
    }

    @Test
    fun `tap can not be changed by other apps and opens what the last notification asks for`() {
        val firstTap = shadowOf(showNotification(id = 1, payload = "first").contentIntent)
        val secondTap = shadowOf(showNotification(id = 2, payload = "second").contentIntent)

        assertTrue(firstTap.flags and PendingIntent.FLAG_IMMUTABLE != 0)
        assertNotEquals(firstTap.requestCode, secondTap.requestCode)
        assertEquals("first", firstTap.savedIntent.getStringExtra("payload"))
        assertEquals("second", secondTap.savedIntent.getStringExtra("payload"))

        val replacedTap = shadowOf(showNotification(id = 1, payload = "third").contentIntent)
        assertEquals("third", replacedTap.savedIntent.getStringExtra("payload"))
    }

    @Test
    fun `notification without an intent opens nothing`() {
        NotificationHelper.showNotification(
            context = application,
            channelId = "messages",
            smallIcon = android.R.drawable.ic_dialog_info,
            title = "Title",
            text = "Text",
            contentIntent = null,
            notificationId = 1
        )

        assertNull(shadowOf(notificationManager).getNotification(1).contentIntent)
    }

    private fun showNotification(id: Int, payload: String = ""): Notification {
        val isShown = NotificationHelper.showNotification(
            context = application,
            channelId = "messages",
            smallIcon = android.R.drawable.ic_dialog_info,
            title = "Title",
            text = "Text",
            contentIntent = Intent(Intent.ACTION_MAIN).putExtra("payload", payload),
            notificationId = id
        )

        assertTrue(isShown)
        return shadowOf(notificationManager).getNotification(id)
    }
}