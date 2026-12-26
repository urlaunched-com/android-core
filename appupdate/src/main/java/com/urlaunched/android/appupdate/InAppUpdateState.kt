package com.urlaunched.android.appupdate

/** What the app should show about an update from Google Play. A `when` needs an `else`, there can be more cases later. */
sealed interface InAppUpdateState {
    data object None : InAppUpdateState

    /** There is a newer version: let the user choose between an update and later. */
    data object Optional : InAppUpdateState

    /** The app has decided that the update is required: let the user do nothing but update. */
    data object Required : InAppUpdateState

    /** The new version is downloaded: offer a restart, which installs it. */
    data object Downloaded : InAppUpdateState
}