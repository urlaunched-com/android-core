package com.urlaunched.android.common.intent

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.browser.customtabs.CustomTabsIntent
import androidx.core.app.ShareCompat
import androidx.core.content.ContextCompat
import com.urlaunched.android.common.navigation.findActivity
import java.net.URLEncoder

/**
 * Every function returns whether an app or a system screen was opened, so the app can say that there is none. The
 * context does not have to be an activity.
 */
object IntentHelper {
    private const val PACKAGE_SCHEME = "package"
    private const val PHONE_SCHEME = "tel"
    private const val PLAIN_TEXT = "text/plain"

    fun openLink(context: Context, url: String): Boolean {
        val intent = Intent(Intent.ACTION_VIEW)
        intent.data = Uri.parse(url)
        return isOpened { ContextCompat.startActivity(context, intent.startableFrom(context), null) }
    }

    fun openCustomTab(context: Context, url: String): Boolean = isOpened {
        val customTabsIntent = CustomTabsIntent.Builder().build()
        customTabsIntent.intent.startableFrom(context)
        customTabsIntent.launchUrl(context, Uri.parse(url))
    }

    fun openSettings(context: Context): Boolean {
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts(PACKAGE_SCHEME, context.packageName, null)
        )
        return isOpened { ContextCompat.startActivity(context, intent.startableFrom(context), null) }
    }

    fun openEmail(context: Context, email: String): Boolean = runCatching {
        Intent(Intent.ACTION_VIEW).apply {
            data = Uri.parse("mailto:?to=${encodeAddress(email)}")
        }.let { context.startActivity(it.startableFrom(context)) }
    }.isSuccess

    fun openEmail(context: Context, email: String, subject: String, text: String): Boolean = runCatching {
        val intent = Intent(Intent.ACTION_VIEW).apply {
            data = Uri.parse(createMailLink(email = email, subject = subject, text = text))
        }
        context.startActivity(intent.startableFrom(context))
    }.isSuccess

    /** Opens the dialer with the number filled in, so no call permission is needed. */
    fun openDialer(context: Context, phoneNumber: String): Boolean = runCatching {
        // Uri.parse would take the end of a number with a # for a fragment
        val intent = Intent(Intent.ACTION_DIAL, Uri.fromParts(PHONE_SCHEME, phoneNumber, null))
        context.startActivity(intent.startableFrom(context))
    }.isSuccess

    /** Opens the notification settings of the app, where the user can allow notifications and switch channels. */
    fun openNotificationSettings(context: Context): Boolean = runCatching {
        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        context.startActivity(intent.startableFrom(context))
    }.isSuccess

    fun sharePlainText(context: Context, text: String): Boolean = isOpened {
        context.startActivity(
            ShareCompat
                .IntentBuilder(context)
                .setText(text)
                .setType(PLAIN_TEXT)
                .createChooserIntent()
                .startableFrom(context)
        )
    }

    internal fun createMailLink(email: String, subject: String, text: String) =
        "mailto:?subject=${encode(subject)}&body=${encode(text)}&to=${encodeAddress(email)}"

    // An address stays readable for the mail apps that do not decode it
    private fun encodeAddress(email: String) = encode(email).replace("%40", "@").replace("%2C", ",")

    // URLEncoder is made for forms, where a space is a plus
    private fun encode(text: String) = URLEncoder.encode(text, "UTF-8").replace("+", "%20")

    // Without an activity there is no task to which the new one could belong
    private fun Intent.startableFrom(context: Context): Intent =
        if (context.findActivity() == null) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) else this

    private inline fun isOpened(startActivity: () -> Unit): Boolean = try {
        startActivity()
        true
    } catch (e: ActivityNotFoundException) {
        e.printStackTrace()
        false
    }
}