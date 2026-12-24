package com.urlaunched.android.appupdate

import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.IntentSenderRequest
import com.urlaunched.android.appupdate.decision.decideUpdate
import com.urlaunched.android.appupdate.decision.isPromptDue
import com.urlaunched.android.appupdate.play.PlayUpdate
import com.urlaunched.android.appupdate.play.PlayUpdateStatus
import com.urlaunched.android.appupdate.play.PlayUpdates
import com.urlaunched.android.appupdate.store.UpdatePromptStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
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
        val update = playUpdates.findUpdate() ?: return@withLock
        val isRequired = update.status != PlayUpdateStatus.NONE && isUpdateRequired(update.toAvailableUpdate())
        val currentTimeMillis = getCurrentTimeMillis()
        val isPromptDue = isPromptDue(
            lastPromptTimeMillis = updatePromptStore.getLastPromptTimeMillis(),
            currentTimeMillis = currentTimeMillis,
            promptInterval = promptInterval
        )

        // The interval starts when the prompt appears, so a check while it is open must not take it away
        val isPromptOpen = _state.value == InAppUpdateState.Optional
        val newState = decideUpdate(
            status = update.status,
            isRequired = isRequired,
            isPromptDue = isPromptDue || isPromptOpen
        )
        _state.value = newState

        if (newState == InAppUpdateState.Optional && !isPromptOpen) {
            updatePromptStore.saveLastPromptTimeMillis(currentTimeMillis)
        }
    }

    override suspend fun startUpdate(launcher: ActivityResultLauncher<IntentSenderRequest>): Boolean {
        val isRequired = _state.value == InAppUpdateState.Required
        postponeUpdate()

        val update = playUpdates.findUpdate() ?: return false
        return when {
            update.status == PlayUpdateStatus.DOWNLOADED -> {
                completeUpdate()
                true
            }

            isRequired -> update.startImmediate(launcher)

            else -> update.startFlexible(launcher, onDownloaded = { _state.value = InAppUpdateState.Downloaded })
        }
    }

    override fun postponeUpdate() {
        if (_state.value != InAppUpdateState.Required) {
            _state.value = InAppUpdateState.None
        }
    }

    override fun completeUpdate() {
        playUpdates.completeUpdate()
    }

    private fun PlayUpdate.toAvailableUpdate() = AvailableUpdate(
        versionCode = versionCode,
        priority = priority,
        stalenessDays = stalenessDays,
        installedVersion = installedVersion
    )
}