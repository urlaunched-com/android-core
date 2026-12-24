package com.urlaunched.android.network

import com.google.firebase.crashlytics.FirebaseCrashlytics
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import org.junit.rules.ExternalResource

class CrashlyticsRule : ExternalResource() {
    val exceptions = mutableListOf<Throwable>()

    override fun before() {
        val crashlytics = mockk<FirebaseCrashlytics>()
        every { crashlytics.recordException(any()) } answers { exceptions += firstArg<Throwable>() }
        mockkStatic(FirebaseCrashlytics::class)
        every { FirebaseCrashlytics.getInstance() } returns crashlytics
    }

    override fun after() {
        unmockkStatic(FirebaseCrashlytics::class)
    }
}