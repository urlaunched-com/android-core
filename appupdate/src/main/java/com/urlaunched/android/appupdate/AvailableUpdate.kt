package com.urlaunched.android.appupdate

import com.urlaunched.android.appupdate.decision.isVersionOlder

/**
 * An update that Google Play offers.
 *
 * @property versionCode the version code of the update. Google Play does not tell its version name.
 * @property priority from 0 to 5, set for the release through the Google Play Developer API, 0 if nothing is set
 * @property stalenessDays for how many days Google Play on this device knows about the update, null if it does not tell
 * @property installedVersion the version name of the installed app
 */
class AvailableUpdate internal constructor(
    val versionCode: Int,
    val priority: Int,
    val stalenessDays: Int?,
    val installedVersion: String
) {
    /**
     * Tells whether the installed version name is lower than the [requiredVersion]: "2.3" allows all of 2.3.x and is
     * above 2.2.9. False if the [requiredVersion] is null, blank or anything but numbers with dots.
     */
    fun isInstalledVersionBelow(requiredVersion: String?): Boolean = isVersionOlder(installedVersion, requiredVersion)
}