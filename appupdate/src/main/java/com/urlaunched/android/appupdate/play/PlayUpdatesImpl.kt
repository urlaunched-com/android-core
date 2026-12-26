package com.urlaunched.android.appupdate.play

import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.IntentSenderRequest
import com.google.android.play.core.appupdate.AppUpdateInfo
import com.google.android.play.core.appupdate.AppUpdateManager
import com.google.android.play.core.appupdate.AppUpdateOptions
import com.google.android.play.core.install.InstallStateUpdatedListener
import com.google.android.play.core.install.model.AppUpdateType
import com.google.android.play.core.install.model.InstallStatus
import com.google.android.play.core.install.model.UpdateAvailability
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

internal class PlayUpdatesImpl(private val appUpdateManager: AppUpdateManager) : PlayUpdates {
    private var downloadListener: InstallStateUpdatedListener? = null

    override suspend fun findUpdate(): PlayUpdate? = suspendCancellableCoroutine { continuation ->
        appUpdateManager.appUpdateInfo
            .addOnSuccessListener { info -> continuation.resume(PlayUpdateImpl(info)) }
            .addOnFailureListener { continuation.resume(null) }
    }

    override fun completeUpdate() {
        appUpdateManager.completeUpdate()
    }

    @Synchronized
    override fun startListening(onDownloaded: () -> Unit) {
        // The user may have cancelled an earlier update before its download, then its listener is still there
        stopListening()

        val listener = InstallStateUpdatedListener { state ->
            when (state.installStatus()) {
                InstallStatus.DOWNLOADED -> {
                    stopListening()
                    onDownloaded()
                }

                InstallStatus.FAILED, InstallStatus.CANCELED -> stopListening()
            }
        }
        appUpdateManager.registerListener(listener)
        downloadListener = listener
    }

    @Synchronized
    private fun stopListening() {
        downloadListener?.let(appUpdateManager::unregisterListener)
        downloadListener = null
    }

    private inner class PlayUpdateImpl(private val info: AppUpdateInfo) : PlayUpdate {
        override val status: PlayUpdateStatus = when {
            info.installStatus() == InstallStatus.DOWNLOADED -> PlayUpdateStatus.DOWNLOADED

            info.updateAvailability() == UpdateAvailability.UPDATE_AVAILABLE -> PlayUpdateStatus.AVAILABLE

            info.updateAvailability() == UpdateAvailability.DEVELOPER_TRIGGERED_UPDATE_IN_PROGRESS ->
                PlayUpdateStatus.IN_PROGRESS

            else -> PlayUpdateStatus.NONE
        }
        override val versionCode: Int = info.availableVersionCode()
        override val priority: Int = info.updatePriority()
        override val stalenessDays: Int? = info.clientVersionStalenessDays()

        override fun startImmediate(launcher: ActivityResultLauncher<IntentSenderRequest>): Boolean =
            start(launcher, AppUpdateType.IMMEDIATE)

        override fun startFlexible(
            launcher: ActivityResultLauncher<IntentSenderRequest>,
            onDownloaded: () -> Unit
        ): Boolean {
            startListening(onDownloaded)
            val isStarted = start(launcher, AppUpdateType.FLEXIBLE)
            if (!isStarted) stopListening()

            return isStarted
        }

        private fun start(launcher: ActivityResultLauncher<IntentSenderRequest>, updateType: Int): Boolean =
            appUpdateManager.startUpdateFlowForResult(info, launcher, AppUpdateOptions.newBuilder(updateType).build())
    }
}