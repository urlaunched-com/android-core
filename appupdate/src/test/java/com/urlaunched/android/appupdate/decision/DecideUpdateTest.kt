package com.urlaunched.android.appupdate.decision

import com.urlaunched.android.appupdate.InAppUpdateState
import com.urlaunched.android.appupdate.play.PlayUpdateStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours

class DecideUpdateTest {
    @Test
    fun `without an update in Google Play nothing is shown, even if one is required`() {
        assertEquals(InAppUpdateState.None, decide(PlayUpdateStatus.NONE, isRequired = true, isPromptDue = true))
    }

    @Test
    fun `required update does not wait for the interval and is resumed when it was left halfway`() {
        (PlayUpdateStatus.entries - PlayUpdateStatus.NONE).forEach { status ->
            assertEquals(InAppUpdateState.Required, decide(status, isRequired = true, isPromptDue = false))
        }
    }

    @Test
    fun `optional update is offered when the prompt is due`() {
        assertEquals(InAppUpdateState.Optional, decide(PlayUpdateStatus.AVAILABLE, isPromptDue = true))
        assertEquals(InAppUpdateState.None, decide(PlayUpdateStatus.AVAILABLE, isPromptDue = false))
    }

    @Test
    fun `optional update is not offered again while it is downloaded`() {
        assertEquals(InAppUpdateState.None, decide(PlayUpdateStatus.IN_PROGRESS, isPromptDue = true))
    }

    @Test
    fun `restart is offered when the update is downloaded`() {
        assertEquals(InAppUpdateState.Downloaded, decide(PlayUpdateStatus.DOWNLOADED, isPromptDue = false))
    }

    @Test
    fun `prompt is due first and then after each interval`() {
        assertTrue(isPromptDue(lastPromptTimeMillis = null))
        assertFalse(isPromptDue(lastPromptTimeMillis = now - 23.hours.inWholeMilliseconds))
        assertTrue(isPromptDue(lastPromptTimeMillis = now - 1.days.inWholeMilliseconds))
    }

    @Test
    fun `prompt is due after the clock was set back`() {
        assertFalse(isPromptDue(lastPromptTimeMillis = now + 1.hours.inWholeMilliseconds))
        assertTrue(isPromptDue(lastPromptTimeMillis = now + 300.days.inWholeMilliseconds))
    }

    private val now = 1_700_000_000_000

    private fun isPromptDue(lastPromptTimeMillis: Long?) =
        isPromptDue(lastPromptTimeMillis, currentTimeMillis = now, promptInterval = 1.days)

    private fun decide(status: PlayUpdateStatus, isRequired: Boolean = false, isPromptDue: Boolean) =
        decideUpdate(status = status, isRequired = isRequired, isPromptDue = isPromptDue)
}