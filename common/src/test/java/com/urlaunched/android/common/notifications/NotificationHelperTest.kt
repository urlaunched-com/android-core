package com.urlaunched.android.common.notifications

import android.app.NotificationManager
import android.content.Context
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class NotificationHelperTest {
    private val notificationManager = mockk<NotificationManager>(relaxed = true)
    private val context = mockk<Context>()

    @Before
    fun setUp() {
        every { context.getSystemService(NotificationManager::class.java) } returns notificationManager
        every { notificationManager.areNotificationsEnabled() } returns true
        every { notificationManager.getNotificationChannel(any()) } returns null
        givenChannel("messages", NotificationManager.IMPORTANCE_HIGH)
        givenChannel("news", NotificationManager.IMPORTANCE_NONE)
    }

    @Test
    fun `notifications of the app are enabled whatever its channels are`() {
        assertTrue(NotificationHelper.areNotificationsEnabled(context))
    }

    @Test
    fun `channel has to exist and to be switched on`() {
        assertTrue(NotificationHelper.areNotificationsEnabled(context, "messages"))
        assertFalse(NotificationHelper.areNotificationsEnabled(context, "news"))
        assertFalse(NotificationHelper.areNotificationsEnabled(context, "unknown"))
    }

    @Test
    fun `no channel is enabled when the app may not show notifications`() {
        every { notificationManager.areNotificationsEnabled() } returns false

        assertFalse(NotificationHelper.areNotificationsEnabled(context))
        assertFalse(NotificationHelper.areNotificationsEnabled(context, "messages"))
    }

    @Test
    fun `nothing is shown in a channel that is switched off`() {
        val isShown = NotificationHelper.showNotification(
            context = context,
            channelId = "news",
            smallIcon = 0,
            title = "Title",
            text = "Text",
            contentIntent = null
        )

        assertFalse(isShown)
        verify(exactly = 0) { notificationManager.notify(any(), any()) }
    }

    private fun givenChannel(id: String, importance: Int) {
        every { notificationManager.getNotificationChannel(id) } returns mockk {
            every { this@mockk.importance } returns importance
        }
    }
}