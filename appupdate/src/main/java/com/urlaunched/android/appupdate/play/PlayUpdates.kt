package com.urlaunched.android.appupdate.play

import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.IntentSenderRequest

/** The part of Google Play that is needed here, so that tests can do without it. */
internal interface PlayUpdates {
    /** Null if Google Play does not answer, for example because the app is not installed from there. */
    suspend fun findUpdate(): PlayUpdate?

    /** Calls [onDownloaded] once, at the end of a download that is running or starts next. */
    fun startListening(onDownloaded: () -> Unit)

    fun completeUpdate()
}

/** Starts one update at most, like the `AppUpdateInfo` behind it. */
internal interface PlayUpdate {
    val status: PlayUpdateStatus
    val versionCode: Int
    val priority: Int
    val stalenessDays: Int?

    fun startImmediate(launcher: ActivityResultLauncher<IntentSenderRequest>): Boolean

    fun startFlexible(launcher: ActivityResultLauncher<IntentSenderRequest>, onDownloaded: () -> Unit): Boolean
}

internal enum class PlayUpdateStatus {
    NONE,
    AVAILABLE,
    IN_PROGRESS,
    DOWNLOADED
}