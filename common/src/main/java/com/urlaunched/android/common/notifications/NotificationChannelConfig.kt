package com.urlaunched.android.common.notifications

/**
 * A channel for [NotificationHelper.createChannels].
 *
 * @param importance one of the `NotificationManager.IMPORTANCE_` constants. Android lets an app only lower the
 * importance of a channel that exists already.
 */
data class NotificationChannelConfig(
    val id: String,
    val name: String,
    val importance: Int,
    val description: String? = null
)