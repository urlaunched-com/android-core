package com.urlaunched.android.appupdate

import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.IntentSenderRequest
import com.urlaunched.android.appupdate.play.PlayUpdate
import com.urlaunched.android.appupdate.play.PlayUpdateStatus
import com.urlaunched.android.appupdate.play.PlayUpdates
import com.urlaunched.android.appupdate.store.UpdatePromptStore
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.seconds

class InAppUpdateManagerTest {
    private val launcher = mockk<ActivityResultLauncher<IntentSenderRequest>>()
    private val playUpdates = FakePlayUpdates()
    private val updatePromptStore = FakeUpdatePromptStore()
    private var isUpdateRequired: suspend (AvailableUpdate) -> Boolean = { false }
    private var currentTimeMillis = 1_700_000_000_000

    private var updateManager = createManager()

    @Test
    fun `optional update stays offered until the user answers and comes back after the interval`() = runTest {
        updateManager.checkForUpdate()
        assertEquals(InAppUpdateState.Optional, updateManager.state.value)

        updateManager.checkForUpdate()
        assertEquals(InAppUpdateState.Optional, updateManager.state.value)

        updateManager.postponeUpdate()
        updateManager.checkForUpdate()
        assertEquals(InAppUpdateState.None, updateManager.state.value)

        currentTimeMillis += 1.days.inWholeMilliseconds
        updateManager.checkForUpdate()
        assertEquals(InAppUpdateState.Optional, updateManager.state.value)
    }

    @Test
    fun `interval outlives the process and starts when the prompt appears`() = runTest {
        updateManager.checkForUpdate()
        currentTimeMillis += 23.hours.inWholeMilliseconds
        updateManager.checkForUpdate()

        updateManager = createManager()
        updateManager.checkForUpdate()
        assertEquals(InAppUpdateState.None, updateManager.state.value)

        currentTimeMillis += 1.hours.inWholeMilliseconds
        updateManager.checkForUpdate()
        assertEquals(InAppUpdateState.Optional, updateManager.state.value)
    }

    @Test
    fun `required update opens over the screen and stays required when the user cancels it`() = runTest {
        isUpdateRequired = { true }

        updateManager.checkForUpdate()
        assertEquals(InAppUpdateState.Required, updateManager.state.value)

        updateManager.postponeUpdate()
        assertTrue(updateManager.startUpdate(launcher))

        assertEquals(listOf("immediate"), playUpdates.calls)
        assertEquals(InAppUpdateState.Required, updateManager.state.value)
    }

    @Test
    fun `app decides with the facts about the update`() = runTest {
        val updates = mutableListOf<AvailableUpdate>()
        isUpdateRequired = { update ->
            updates += update
            update.isInstalledVersionBelow("1.3")
        }

        updateManager.checkForUpdate()

        assertEquals(InAppUpdateState.Required, updateManager.state.value)
        with(updates.single()) {
            assertEquals(5, versionCode)
            assertEquals(4, priority)
            assertEquals(7, stalenessDays)
            assertEquals("1.2.0", installedVersion)
            assertTrue(isInstalledVersionBelow("1.2.1"))
            listOf("1.2", null, "", "latest").forEach { assertFalse("$it", isInstalledVersionBelow(it)) }
        }
    }

    @Test
    fun `app is not asked without an update`() = runTest {
        isUpdateRequired = { error("There is no update") }
        playUpdates.status = PlayUpdateStatus.NONE

        updateManager.checkForUpdate()

        assertEquals(InAppUpdateState.None, updateManager.state.value)
    }

    @Test
    fun `update is not required any more when the app changes its mind`() = runTest {
        isUpdateRequired = { true }
        updateManager.checkForUpdate()

        isUpdateRequired = { false }
        updateManager.postponeUpdate()
        updateManager.checkForUpdate()

        assertEquals(InAppUpdateState.Optional, updateManager.state.value)
    }

    @Test
    fun `optional update is downloaded in the background and then offers a restart`() = runTest {
        updateManager.checkForUpdate()

        assertTrue(updateManager.startUpdate(launcher))
        assertEquals(listOf("flexible"), playUpdates.calls)
        assertEquals(InAppUpdateState.None, updateManager.state.value)

        playUpdates.onDownloaded()
        assertEquals(InAppUpdateState.Downloaded, updateManager.state.value)

        updateManager.completeUpdate()
        assertEquals(listOf("flexible", "complete"), playUpdates.calls)
    }

    @Test
    fun `update that is downloaded already is installed at once`() = runTest {
        isUpdateRequired = { true }
        playUpdates.status = PlayUpdateStatus.DOWNLOADED
        updateManager.checkForUpdate()

        assertTrue(updateManager.startUpdate(launcher))

        assertEquals(listOf("complete"), playUpdates.calls)
    }

    @Test
    fun `app hears when Google Play cannot update it`() = runTest {
        updateManager.checkForUpdate()
        playUpdates.canStart = false
        assertFalse(updateManager.startUpdate(launcher))

        playUpdates.status = null
        assertFalse(updateManager.startUpdate(launcher))
    }

    @Test
    fun `state stays when Google Play does not answer`() = runTest {
        isUpdateRequired = { true }
        updateManager.checkForUpdate()

        playUpdates.status = null
        updateManager.checkForUpdate()

        assertEquals(InAppUpdateState.Required, updateManager.state.value)
    }

    @Test
    fun `update is not required when the app fails to decide`() = runTest {
        listOf<suspend (AvailableUpdate) -> Boolean>(
            { throw IOException("No network") },
            { withTimeout(1.seconds) { awaitCancellation() } }
        ).forEach {
            updateManager = createManager()
            updatePromptStore.lastPromptTimeMillis = null
            isUpdateRequired = it

            updateManager.checkForUpdate()

            assertEquals(InAppUpdateState.Optional, updateManager.state.value)
        }
    }

    @Test
    fun `cancelled check changes nothing`() = runTest {
        isUpdateRequired = { awaitCancellation() }
        val check = launch { updateManager.checkForUpdate() }
        runCurrent()

        check.cancelAndJoin()

        assertEquals(InAppUpdateState.None, updateManager.state.value)
        assertEquals(null, updatePromptStore.lastPromptTimeMillis)
    }

    @Test
    fun `prompt stays until Google Play has started the update`() = runTest {
        updateManager.checkForUpdate()
        playUpdates.isAnswering = CompletableDeferred()

        val start = launch { updateManager.startUpdate(launcher) }
        runCurrent()
        assertEquals(InAppUpdateState.Optional, updateManager.state.value)

        // For example with the scope of a dialog
        start.cancelAndJoin()
        assertEquals(InAppUpdateState.Optional, updateManager.state.value)

        playUpdates.isAnswering = CompletableDeferred(Unit)
        playUpdates.canStart = false
        assertFalse(updateManager.startUpdate(launcher))
        assertEquals(InAppUpdateState.Optional, updateManager.state.value)
    }

    @Test
    fun `download that ends during a check stays downloaded`() = runTest {
        updateManager.checkForUpdate()
        updateManager.startUpdate(launcher)
        playUpdates.status = PlayUpdateStatus.IN_PROGRESS
        val isRequired = CompletableDeferred<Boolean>()
        isUpdateRequired = { isRequired.await() }

        val check = launch { updateManager.checkForUpdate() }
        runCurrent()
        playUpdates.onDownloaded()
        isRequired.complete(false)
        check.join()

        assertEquals(InAppUpdateState.Downloaded, updateManager.state.value)
    }

    @Test
    fun `downloaded update that is gone is not offered any more`() = runTest {
        playUpdates.status = PlayUpdateStatus.DOWNLOADED
        updateManager.checkForUpdate()
        assertEquals(InAppUpdateState.Downloaded, updateManager.state.value)

        playUpdates.status = PlayUpdateStatus.NONE
        updateManager.checkForUpdate()

        assertEquals(InAppUpdateState.None, updateManager.state.value)
    }

    @Test
    fun `required update stays required when its download ends`() = runTest {
        updateManager.checkForUpdate()
        updateManager.startUpdate(launcher)
        playUpdates.status = PlayUpdateStatus.IN_PROGRESS
        isUpdateRequired = { true }
        updateManager.checkForUpdate()

        playUpdates.onDownloaded()

        assertEquals(InAppUpdateState.Required, updateManager.state.value)
    }

    @Test
    fun `second check waits for the first one, so an old answer does not win`() = runTest {
        val isRequired = CompletableDeferred<Boolean>()
        isUpdateRequired = { isRequired.await() }
        val firstCheck = launch { updateManager.checkForUpdate() }
        runCurrent()

        playUpdates.status = PlayUpdateStatus.NONE
        val secondCheck = launch { updateManager.checkForUpdate() }
        runCurrent()
        isRequired.complete(true)
        joinAll(firstCheck, secondCheck)

        assertEquals(InAppUpdateState.None, updateManager.state.value)
    }

    private fun createManager(): InAppUpdateManager = InAppUpdateManagerImpl(
        playUpdates = playUpdates,
        updatePromptStore = updatePromptStore,
        installedVersion = "1.2.0",
        promptInterval = 1.days,
        getCurrentTimeMillis = { currentTimeMillis },
        isUpdateRequired = { isUpdateRequired(it) }
    )

    private class FakeUpdatePromptStore : UpdatePromptStore {
        var lastPromptTimeMillis: Long? = null

        override suspend fun getLastPromptTimeMillis(): Long? = lastPromptTimeMillis

        override suspend fun saveLastPromptTimeMillis(timeMillis: Long) {
            lastPromptTimeMillis = timeMillis
        }
    }

    private class FakePlayUpdates : PlayUpdates {
        val calls = mutableListOf<String>()
        var status: PlayUpdateStatus? = PlayUpdateStatus.AVAILABLE
        var canStart = true
        var isAnswering = CompletableDeferred(Unit)
        var onDownloaded: () -> Unit = {}

        override suspend fun findUpdate(): PlayUpdate? {
            isAnswering.await()
            return status?.let(::FakePlayUpdate)
        }

        override fun startListening(onDownloaded: () -> Unit) {
            this.onDownloaded = onDownloaded
        }

        override fun completeUpdate() {
            calls += "complete"
        }

        private inner class FakePlayUpdate(override val status: PlayUpdateStatus) : PlayUpdate {
            override val versionCode = 5
            override val priority = 4
            override val stalenessDays = 7

            override fun startImmediate(launcher: ActivityResultLauncher<IntentSenderRequest>): Boolean {
                calls += "immediate"
                return canStart
            }

            override fun startFlexible(
                launcher: ActivityResultLauncher<IntentSenderRequest>,
                onDownloaded: () -> Unit
            ): Boolean {
                calls += "flexible"
                this@FakePlayUpdates.onDownloaded = onDownloaded
                return canStart
            }
        }
    }
}