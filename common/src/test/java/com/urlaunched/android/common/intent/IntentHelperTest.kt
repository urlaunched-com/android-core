package com.urlaunched.android.common.intent

import android.app.Activity
import android.content.Intent
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class IntentHelperTest {
    @Test
    fun `dialer opens with the whole number and does not call`() {
        val activity = Robolectric.buildActivity(Activity::class.java).get()

        IntentHelper.openDialer(activity, "*100#")

        val intent = shadowOf(activity).nextStartedActivity
        assertEquals(Intent.ACTION_DIAL, intent.action)
        assertEquals("*100#", intent.data?.schemeSpecificPart)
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
}