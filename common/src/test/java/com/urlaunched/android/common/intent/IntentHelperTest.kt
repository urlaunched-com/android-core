package com.urlaunched.android.common.intent

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class IntentHelperTest {
    private val functions = listOf<(Context) -> Boolean>(
        { IntentHelper.openLink(it, "https://example.com") },
        { IntentHelper.openCustomTab(it, "https://example.com") },
        { IntentHelper.openSettings(it) },
        { IntentHelper.openEmail(it, "user@example.com") },
        { IntentHelper.openEmail(it, "user@example.com", "subject", "text") },
        { IntentHelper.openDialer(it, "123") },
        { IntentHelper.openNotificationSettings(it) },
        { IntentHelper.sharePlainText(it, "text") }
    )

    @Test
    fun `dialer opens with the whole number and does not call`() {
        val activity = Robolectric.buildActivity(Activity::class.java).get()

        IntentHelper.openDialer(activity, "*100#")

        val intent = shadowOf(activity).nextStartedActivity
        assertEquals(Intent.ACTION_DIAL, intent.action)
        assertEquals("*100#", intent.data?.schemeSpecificPart)
    }

    @Test
    fun `every function tells whether something was opened`() {
        val activity = Robolectric.buildActivity(Activity::class.java).get()

        assertEquals(functions.map { true }, functions.map { it(activity) })

        // From here on an intent needs an app that takes it, and there is none
        shadowOf(RuntimeEnvironment.getApplication()).checkActivities(true)

        assertEquals(functions.map { false }, functions.map { it(activity) })
    }

    @Test
    fun `every function works with a context that is not an activity`() {
        val application = RuntimeEnvironment.getApplication()

        listOf(application, ContextWrapper(application)).forEach { context ->
            assertEquals(functions.map { true }, functions.map { it(context) })
        }

        assertEquals(functions.size * 2, startedActivities().count { it.isInNewTask })
    }

    @Test
    fun `activity opens the other one in its own task`() {
        val activity = Robolectric.buildActivity(Activity::class.java).get()

        listOf(activity, ContextWrapper(ContextWrapper(activity))).forEach { context ->
            assertEquals(functions.map { true }, functions.map { it(context) })
        }

        assertEquals(functions.size * 2, startedActivities().count { !it.isInNewTask })
    }

    @Test
    fun `subject and text with special characters do not break the mail link`() {
        assertEquals(
            "mailto:?subject=Q%26A%20%231&body=1%2B1%3D2%0ASure%3F&to=user%2Btag@example.com",
            IntentHelper.createMailLink(email = "user+tag@example.com", subject = "Q&A #1", text = "1+1=2\nSure?")
        )
    }

    @Test
    fun `several addresses stay separated`() {
        assertEquals(
            "mailto:?subject=&body=&to=first@example.com,second@example.com",
            IntentHelper.createMailLink(email = "first@example.com,second@example.com", subject = "", text = "")
        )
    }

    private fun startedActivities(): List<Intent> {
        val application = shadowOf(RuntimeEnvironment.getApplication())
        return generateSequence { application.nextStartedActivity }.toList()
    }

    private val Intent.isInNewTask: Boolean
        get() = flags and Intent.FLAG_ACTIVITY_NEW_TASK != 0
}