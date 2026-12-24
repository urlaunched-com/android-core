package com.urlaunched.android.appupdate.decision

import com.urlaunched.android.appupdate.InAppUpdateState
import com.urlaunched.android.appupdate.play.PlayUpdateStatus
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds

/** An update that Google Play does not offer is not required either: the user would have no way to go on. */
internal fun decideUpdate(status: PlayUpdateStatus, isRequired: Boolean, isPromptDue: Boolean): InAppUpdateState =
    when {
        status == PlayUpdateStatus.NONE -> InAppUpdateState.None
        isRequired -> InAppUpdateState.Required
        status == PlayUpdateStatus.DOWNLOADED -> InAppUpdateState.Downloaded
        status == PlayUpdateStatus.AVAILABLE && isPromptDue -> InAppUpdateState.Optional
        else -> InAppUpdateState.None
    }

internal fun isPromptDue(lastPromptTimeMillis: Long?, currentTimeMillis: Long, promptInterval: Duration): Boolean {
    if (lastPromptTimeMillis == null) return true

    // After the user sets the clock back, the last prompt may be far in the future
    return (currentTimeMillis - lastPromptTimeMillis).milliseconds.absoluteValue >= promptInterval
}