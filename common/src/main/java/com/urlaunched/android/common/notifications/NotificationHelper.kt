package com.urlaunched.android.common.notifications

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.annotation.DrawableRes
import androidx.core.app.NotificationCompat
import kotlin.random.Random

object NotificationHelper {
    /** Creates the channels. Channels that exist already get the new name and description. */
    fun createChannels(context: Context, channels: List<NotificationChannelConfig>) {
        val notificationChannels = channels.map { channel ->
            NotificationChannel(channel.id, channel.name, channel.importance).apply {
                description = channel.description
            }
        }

        context.notificationManager.createNotificationChannels(notificationChannels)
    }

    /**
     * Tells whether the user lets the app show notifications and, with a [channelId], whether this channel exists and
     * is not switched off. Since Android 13 it is false until the user grants `android.permission.POST_NOTIFICATIONS`.
     */
    fun areNotificationsEnabled(context: Context, channelId: String? = null): Boolean {
        val notificationManager = context.notificationManager
        if (!notificationManager.areNotificationsEnabled()) return false
        if (channelId == null) return true

        val importance = notificationManager.getNotificationChannel(channelId)?.importance
        return importance != null && importance != NotificationManager.IMPORTANCE_NONE
    }

    /**
     * Shows a notification that expands to the whole [text] and disappears when it is tapped.
     *
     * The app has to declare `android.permission.POST_NOTIFICATIONS`, ask for it since Android 13 and create the
     * channel with [createChannels].
     *
     * ```
     * NotificationHelper.showNotification(
     *     context = context,
     *     channelId = "messages",
     *     smallIcon = R.drawable.ic_notification,
     *     title = title,
     *     text = body,
     *     contentIntent = NotificationHelper.createLaunchIntent(context)?.putExtra("payload", payload)
     * )
     * ```
     *
     * The extras of the [contentIntent] arrive in `onCreate` of the activity when it has to be started, and in
     * `onNewIntent` when it is running already. Handle them in both.
     *
     * Android puts several notifications without a group into a bundle. A tap on the closed bundle opens the app
     * without the extras. If the app needs them, group the notifications in [configure] and add a summary with its own
     * intent.
     *
     * @param contentIntent the activity to open on a tap, null if a tap opens nothing
     * @param notificationId a notification with the same id is replaced; by default each one is new
     * @param lockScreenVisibility one of the `NotificationCompat.VISIBILITY_` constants. By default the text is hidden
     * on the lock screen if the user hides sensitive content there.
     * @param configure changes the notification before it is shown, for example its color or category
     * @return false if nothing was shown because notifications are not enabled, see [areNotificationsEnabled]
     */
    fun showNotification(
        context: Context,
        channelId: String,
        @DrawableRes smallIcon: Int,
        title: String?,
        text: String?,
        contentIntent: Intent? = createLaunchIntent(context),
        notificationId: Int = Random.nextInt(),
        lockScreenVisibility: Int = NotificationCompat.VISIBILITY_PRIVATE,
        configure: NotificationCompat.Builder.() -> Unit = {}
    ): Boolean {
        if (!areNotificationsEnabled(context, channelId)) return false

        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(smallIcon)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(contentIntent?.let { createPendingIntent(context, notificationId, it) })
            .setVisibility(lockScreenVisibility)
            .setAutoCancel(true)
            .apply(configure)
            .build()

        context.notificationManager.notify(notificationId, notification)
        return true
    }

    /** An intent that brings the app to the front, or starts it. Null if the app has no launcher activity. */
    fun createLaunchIntent(context: Context): Intent? =
        context.packageManager.getLaunchIntentForPackage(context.packageName)
            ?.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)

    // The id as the request code keeps the extras of one notification from getting into another
    private fun createPendingIntent(context: Context, notificationId: Int, intent: Intent): PendingIntent =
        PendingIntent.getActivity(
            context,
            notificationId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

    private val Context.notificationManager: NotificationManager
        get() = getSystemService(NotificationManager::class.java)
}