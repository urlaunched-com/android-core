package com.urlaunched.android.appupdate

import android.content.Context
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.IntentSenderRequest
import com.google.android.play.core.appupdate.AppUpdateManagerFactory
import com.urlaunched.android.appupdate.play.PlayUpdatesImpl
import com.urlaunched.android.appupdate.store.UpdatePromptStoreImpl
import kotlinx.coroutines.flow.StateFlow
import kotlin.time.Duration

/**
 * Finds updates of the app in Google Play and tells what to show about them. The dialogs are up to the app.
 *
 * ```
 * val updateLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) {}
 *
 * LifecycleResumeEffect(Unit) {
 *     scope.launch { updateManager.checkForUpdate() }
 *     onPauseOrDispose {}
 * }
 *
 * when (updateState) {
 *     InAppUpdateState.Optional -> UpdateDialog(
 *         onUpdateClick = {
 *             scope.launch { if (!updateManager.startUpdate(updateLauncher)) openStorePage() }
 *         },
 *         onLaterClick = updateManager::postponeUpdate
 *     )
 *     ...
 *     else -> {}
 * }
 * ```
 */
interface InAppUpdateManager {
    val state: StateFlow<InAppUpdateState>

    /**
     * Asks Google Play and updates the [state]. Call it each time the app comes to the front: meanwhile an update can
     * be published, downloaded or left halfway. If Google Play does not answer, the state stays.
     */
    suspend fun checkForUpdate()

    /**
     * Opens the update of Google Play: over the whole screen if it is required, otherwise with a download in the
     * background. The prompt disappears when Google Play has started an update that is not required. After a required
     * update that the user cancels the state is still [InAppUpdateState.Required].
     *
     * Call it on the main thread and in a scope that lives as long as the screen.
     *
     * @param launcher is registered with `ActivityResultContracts.StartIntentSenderForResult`; its result is not needed
     * @return false if Google Play cannot update the app from inside, then open its store page. The state stays in this
     * case
     */
    suspend fun startUpdate(launcher: ActivityResultLauncher<IntentSenderRequest>): Boolean

    /**
     * Hides an update that is not required. It is offered again after the prompt interval, a downloaded one at the next
     * check.
     */
    fun postponeUpdate()

    /** Installs the downloaded update, which restarts the app. */
    fun completeUpdate()
}

/**
 * Creates the manager. Keep one for the whole app.
 *
 * The app decides which updates are required:
 *
 * ```
 * // The oldest version that may still be used comes from a config
 * isUpdateRequired = { update -> update.isInstalledVersionBelow(config.getOldestVersion()) }
 *
 * // Every update
 * isUpdateRequired = { true }
 *
 * // Releases with a high priority
 * isUpdateRequired = { update -> update.priority >= 4 }
 * ```
 *
 * @param promptInterval for how long an update that is not required is not offered again
 * @param isUpdateRequired tells whether the user has to install the update. It is asked at each check that finds one.
 * If it throws an exception, the update is not required.
 */
fun createInAppUpdateManager(
    context: Context,
    promptInterval: Duration,
    isUpdateRequired: suspend (update: AvailableUpdate) -> Boolean
): InAppUpdateManager {
    val appContext = context.applicationContext

    return InAppUpdateManagerImpl(
        playUpdates = PlayUpdatesImpl(AppUpdateManagerFactory.create(appContext)),
        updatePromptStore = UpdatePromptStoreImpl(appContext),
        installedVersion = appContext.packageManager.getPackageInfo(appContext.packageName, 0).versionName.orEmpty(),
        promptInterval = promptInterval,
        isUpdateRequired = isUpdateRequired
    )
}