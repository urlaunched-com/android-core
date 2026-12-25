package com.urlaunched.android.common.intent

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.browser.customtabs.CustomTabsIntent
import androidx.core.app.ShareCompat
import androidx.core.content.ContextCompat
import java.net.URLEncoder

/** Every function returns whether an app or a system screen was opened, so the app can say that there is none. */
object IntentHelper {
    private const val PACKAGE_SCHEME = "package"
    private const val PHONE_SCHEME = "tel"
    private const val PLAIN_TEXT = "text/plain"

    fun openLink(context: Context, url: String): Boolean {
        val intent = Intent(Intent.ACTION_VIEW)
        intent.data = Uri.parse(url)
        return isOpened { ContextCompat.startActivity(context, intent, null) }
    }

    fun openCustomTab(context: Context, url: String): Boolean =
        isOpened { CustomTabsIntent.Builder().build().launchUrl(context, Uri.parse(url)) }

    fun openSettings(context: Context): Boolean {
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts(PACKAGE_SCHEME, context.packageName, null)
        )
        return isOpened { ContextCompat.startActivity(context, intent, null) }
    }

    fun openEmail(context: Context, email: String): Boolean = runCatching {
        Intent(Intent.ACTION_VIEW).apply {
            data = Uri.parse("mailto:?to=${encodeAddress(email)}")
        }.let { context.startActivity(it) }
    }.isSuccess

    fun openEmail(context: Context, email: String, subject: String, text: String): Boolean = runCatching {
        val intent = Intent(Intent.ACTION_VIEW).apply {
            data = Uri.parse(createMailLink(email = email, subject = subject, text = text))
        }
        context.startActivity(intent)
    }.isSuccess

    /** Opens the dialer with the number filled in, so no call permission is needed. */
    fun openDialer(context: Context, phoneNumber: String): Boolean = runCatching {
        // Uri.parse would take the end of a number with a # for a fragment
        context.startActivity(Intent(Intent.ACTION_DIAL, Uri.fromParts(PHONE_SCHEME, phoneNumber, null)))
    }.isSuccess

    /** Opens the notification settings of the app, where the user can allow notifications and switch channels. */
    fun openNotificationSettings(context: Context): Boolean = runCatching {
        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        context.startActivity(intent)
    }.isSuccess

    fun sharePlainText(context: Context, text: String): Boolean = isOpened {
        context.startActivity(
            ShareCompat
                .IntentBuilder(context)
                .setText(text)
                .setType(PLAIN_TEXT)
                .createChooserIntent()
        )
    }

    internal fun createMailLink(email: String, subject: String, text: String) =
        "mailto:?subject=${encode(subject)}&body=${encode(text)}&to=${encodeAddress(email)}"

    // An address stays readable for the mail apps that do not decode it
    private fun encodeAddress(email: String) = encode(email).replace("%40", "@").replace("%2C", ",")

    // URLEncoder is made for forms, where a space is a plus
    private fun encode(text: String) = URLEncoder.encode(text, "UTF-8").replace("+", "%20")

    private inline fun isOpened(startActivity: () -> Unit): Boolean = try {
        startActivity()
        true
    } catch (e: ActivityNotFoundException) {
        e.printStackTrace()
        false
    }
}