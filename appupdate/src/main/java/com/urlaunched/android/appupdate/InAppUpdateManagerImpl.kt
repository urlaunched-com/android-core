package com.urlaunched.android.appupdate

import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.IntentSenderRequest
import com.urlaunched.android.appupdate.decision.decideUpdate
import com.urlaunched.android.appupdate.decision.isPromptDue
import com.urlaunched.android.appupdate.play.PlayUpdate
import com.urlaunched.android.appupdate.play.PlayUpdateStatus
import com.urlaunched.android.appupdate.play.PlayUpdates
import com.urlaunched.android.appupdate.store.UpdatePromptStore
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.time.Duration

internal class InAppUpdateManagerImpl(
    private val playUpdates: PlayUpdates,
    private val updatePromptStore: UpdatePromptStore,
    private val installedVersion: String,
    private val promptInterval: Duration,
    private val getCurrentTimeMillis: () -> Long = System::currentTimeMillis,
    private val isUpdateRequired: suspend (update: AvailableUpdate) -> Boolean
) : InAppUpdateManager {
    private val _state = MutableStateFlow<InAppUpdateState>(InAppUpdateState.None)
    override val state: StateFlow<InAppUpdateState> = _state.asStateFlow()

    private val checkMutex = Mutex()

    override suspend fun checkForUpdate() = checkMutex.withLock {
        val previousState = _state.value
        val update = playUpdates.findUpdate() ?: return@withLock
        if (update.status == PlayUpdateStatus.IN_PROGRESS) playUpdates.startListening(::onDownloaded)

        val isRequired = update.status != PlayUpdateStatus.NONE && isRequired(update.toAvailableUpdate())
        val currentTimeMillis = getCurrentTimeMillis()
        val isPromptDue = isPromptDue(
            lastPromptTimeMillis = updatePromptStore.getLastPromptTimeMillis(),
            currentTimeMillis = currentTimeMillis,
            promptInterval = promptInterval
        )

        var isPromptNew = false
        _state.update { state ->
            // The download can end after Google Play has answered
            val isDownloadedMeanwhile = state == InAppUpdateState.Downloaded && state != previousState
            // The interval starts when the prompt appears, so a check while it is open must not take it away
            val isPromptOpen = state == InAppUpdateState.Optional

            val newState = decideUpdate(
                status = if (isDownloadedMeanwhile) PlayUpdateStatus.DOWNLOADED else update.status,
                isRequired = isRequired,
                isPromptDue = isPromptDue || isPromptOpen
            )
            isPromptNew = newState == InAppUpdateState.Optional && !isPromptOpen
            newState
        }

        if (isPromptNew) updatePromptStore.saveLastPromptTimeMillis(currentTimeMillis)
    }

    override suspend fun startUpdate(launcher: ActivityResultLauncher<IntentSenderRequest>): Boolean {
        val update = playUpdates.findUpdate() ?: return false
        val isStarted = when {
            update.status == PlayUpdateStatus.DOWNLOADED -> {
                completeUpdate()
                true
            }

            _state.value == InAppUpdateState.Required -> update.startImmediate(launcher)

            else -> update.startFlexible(launcher, ::onDownloaded)
        }

        if (isStarted) postponeUpdate()
        return isStarted
    }

    override fun postponeUpdate() = setUnlessRequired(InAppUpdateState.None)

    override fun completeUpdate() {
        playUpdates.completeUpdate()
    }

    private fun onDownloaded() = setUnlessRequired(InAppUpdateState.Downloaded)

    private fun setUnlessRequired(newState: InAppUpdateState) = _state.update { state ->
        if (state == InAppUpdateState.Required) state else newState
    }

    private suspend fun isRequired(update: AvailableUpdate): Boolean = try {
        isUpdateRequired(update)
    } catch (e: Exception) {
        // The check is cancelled, unlike with the exception of a timeout inside
        currentCoroutineContext().ensureActive()
        e.printStackTrace()
        false
    }

    private fun PlayUpdate.toAvailableUpdate() = AvailableUpdate(
        versionCode = versionCode,
        priority = priority,
        stalenessDays = stalenessDays,
        installedVersion = installedVersion
    )
}