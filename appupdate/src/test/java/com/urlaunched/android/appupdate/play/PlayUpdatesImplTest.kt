package com.urlaunched.android.appupdate.play

import android.app.Application
import android.os.Looper
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.IntentSenderRequest
import com.google.android.play.core.appupdate.AppUpdateManager
import com.google.android.play.core.appupdate.testing.FakeAppUpdateManager
import com.google.android.play.core.install.InstallStateUpdatedListener
import com.google.android.play.core.install.model.AppUpdateType
import com.urlaunched.android.appupdate.AvailableUpdate
import com.urlaunched.android.appupdate.InAppUpdateManager
import com.urlaunched.android.appupdate.InAppUpdateManagerImpl
import com.urlaunched.android.appupdate.InAppUpdateState
import com.urlaunched.android.appupdate.store.UpdatePromptStore
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.async
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import kotlin.time.Duration.Companion.days

/** The manager with the fake of Google Play that comes with its library. */
@RunWith(RobolectricTestRunner::class)
class PlayUpdatesImplTest {
    private val application: Application = RuntimeEnvironment.getApplication()
    private val launcher = mockk<ActivityResultLauncher<IntentSenderRequest>>(relaxed = true)
    private val googlePlay = FakeAppUpdateManager(application)
    private val listeners = mutableListOf<InstallStateUpdatedListener>()
    private var isUpdateRequired: (AvailableUpdate) -> Boolean = { false }
    private var updateManager = createManager()

    @Test
    fun `optional update is downloaded in the background and installed after it`() {
        googlePlay.setUpdateAvailable(5)
        checkForUpdate()
        assertEquals(InAppUpdateState.Optional, updateManager.state.value)

        assertTrue(startUpdate())
        assertTrue(googlePlay.isConfirmationDialogVisible)
        startDownload()
        checkForUpdate()
        assertEquals(InAppUpdateState.None, updateManager.state.value)

        completeDownload()
        assertEquals(InAppUpdateState.Downloaded, updateManager.state.value)
        assertEquals(0, listeners.size)

        updateManager.completeUpdate()
        assertTrue(googlePlay.isInstallSplashScreenVisible)
    }

    @Test
    fun `end of the download is noticed after a restart of the app`() {
        startDownloadAndRestart()

        checkForUpdate()
        assertEquals(InAppUpdateState.None, updateManager.state.value)
        completeDownload()

        assertEquals(InAppUpdateState.Downloaded, updateManager.state.value)
        assertEquals(0, listeners.size)
    }

    @Test
    fun `update that was downloaded before the start of the app is offered`() {
        startDownloadAndRestart()
        completeDownload()

        checkForUpdate()

        assertEquals(InAppUpdateState.Downloaded, updateManager.state.value)
    }

    @Test
    fun `nobody listens after a download that failed or did not start`() {
        googlePlay.setUpdateAvailable(5, AppUpdateType.IMMEDIATE)
        assertFalse(startUpdate())
        assertEquals(0, listeners.size)

        googlePlay.setUpdateAvailable(5)
        startUpdate()
        assertEquals(1, listeners.size)
        startDownload()
        googlePlay.downloadFails()
        idle()

        assertEquals(0, listeners.size)
        assertEquals(InAppUpdateState.None, updateManager.state.value)
    }

    @Test
    fun `required update opens over the whole screen`() {
        googlePlay.setUpdateAvailable(5)
        isUpdateRequired = { true }
        checkForUpdate()

        assertTrue(startUpdate())

        assertTrue(googlePlay.isImmediateFlowVisible)
        assertEquals(InAppUpdateState.Required, updateManager.state.value)
    }

    @Test
    fun `app gets the facts from Google Play`() {
        googlePlay.setUpdateAvailable(5)
        googlePlay.setUpdatePriority(4)
        googlePlay.setClientVersionStalenessDays(7)
        val updates = mutableListOf<AvailableUpdate>()
        isUpdateRequired = { updates.add(it) }

        checkForUpdate()

        assertEquals(listOf(5, 4, 7), updates.single().run { listOf(versionCode, priority, stalenessDays) })
    }

    @Test
    fun `without an update nothing is offered`() {
        googlePlay.setUpdateNotAvailable()

        checkForUpdate()

        assertEquals(InAppUpdateState.None, updateManager.state.value)
    }

    private fun startDownloadAndRestart() {
        googlePlay.setUpdateAvailable(5)
        startUpdate()
        startDownload()
        // The listeners end with the process
        listeners.toList().forEach(googlePlay::unregisterListener)
        listeners.clear()
        updateManager = createManager()
    }

    private fun startDownload() {
        googlePlay.userAcceptsUpdate()
        googlePlay.downloadStarts()
        idle()
    }

    private fun completeDownload() {
        googlePlay.downloadCompletes()
        idle()
    }

    private fun checkForUpdate() = await { updateManager.checkForUpdate() }

    private fun startUpdate(): Boolean = await { updateManager.startUpdate(launcher) }

    private fun idle() = shadowOf(Looper.getMainLooper()).idle()

    // Google Play answers on the main thread, which runs the test
    @OptIn(ExperimentalCoroutinesApi::class, kotlinx.coroutines.DelicateCoroutinesApi::class)
    private fun <T> await(block: suspend () -> T): T {
        val result = GlobalScope.async(Dispatchers.Unconfined) { block() }
        idle()
        return result.getCompleted()
    }

    private fun createManager(): InAppUpdateManager = InAppUpdateManagerImpl(
        playUpdates = PlayUpdatesImpl(RecordingAppUpdateManager()),
        updatePromptStore = NoUpdatePromptStore,
        installedVersion = "1.2.0",
        promptInterval = 1.days,
        isUpdateRequired = { isUpdateRequired(it) }
    )

    private inner class RecordingAppUpdateManager : AppUpdateManager by googlePlay {
        override fun registerListener(listener: InstallStateUpdatedListener) {
            listeners += listener
            googlePlay.registerListener(listener)
        }

        override fun unregisterListener(listener: InstallStateUpdatedListener) {
            listeners -= listener
            googlePlay.unregisterListener(listener)
        }
    }

    private object NoUpdatePromptStore : UpdatePromptStore {
        override suspend fun getLastPromptTimeMillis(): Long? = null
        override suspend fun saveLastPromptTimeMillis(timeMillis: Long) = Unit
    }
}