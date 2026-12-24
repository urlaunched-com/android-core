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

object IntentHelper {
    private const val PACKAGE_SCHEME = "package"
    private const val PHONE_SCHEME = "tel"
    private const val PLAIN_TEXT = "text/plain"

    fun openLink(context: Context, url: String) {
        val intent = Intent(Intent.ACTION_VIEW)
        intent.data = Uri.parse(url)
        ignoreMissingApp { ContextCompat.startActivity(context, intent, null) }
    }

    fun openCustomTab(context: Context, url: String) {
        ignoreMissingApp { CustomTabsIntent.Builder().build().launchUrl(context, Uri.parse(url)) }
    }

    fun openSettings(context: Context) {
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts(PACKAGE_SCHEME, context.packageName, null)
        )
        ignoreMissingApp { ContextCompat.startActivity(context, intent, null) }
    }

    fun openEmail(context: Context, email: String) {
        runCatching {
            Intent(Intent.ACTION_VIEW).apply {
                data = Uri.parse("mailto:?to=${encodeAddress(email)}")
            }.let { context.startActivity(it) }
        }
    }

    fun openEmail(context: Context, email: String, subject: String, text: String) {
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW).apply {
                data = Uri.parse(createMailLink(email = email, subject = subject, text = text))
            }
            context.startActivity(intent)
        }
    }

    /** Opens the dialer with the number filled in, so no call permission is needed. Without a dialer nothing happens. */
    fun openDialer(context: Context, phoneNumber: String) {
        runCatching {
            // Uri.parse would take the end of a number with a # for a fragment
            context.startActivity(Intent(Intent.ACTION_DIAL, Uri.fromParts(PHONE_SCHEME, phoneNumber, null)))
        }
    }

    /** Opens the notification settings of the app, where the user can allow notifications and switch channels. */
    fun openNotificationSettings(context: Context) {
        runCatching {
            val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            context.startActivity(intent)
        }
    }

    fun sharePlainText(context: Context, text: String) {
        ignoreMissingApp {
            context.startActivity(
                ShareCompat
                    .IntentBuilder(context)
                    .setText(text)
                    .setType(PLAIN_TEXT)
                    .createChooserIntent()
            )
        }
    }

    internal fun createMailLink(email: String, subject: String, text: String) =
        "mailto:?subject=${encode(subject)}&body=${encode(text)}&to=${encodeAddress(email)}"

    // An address stays readable for the mail apps that do not decode it
    private fun encodeAddress(email: String) = encode(email).replace("%40", "@").replace("%2C", ",")

    // URLEncoder is made for forms, where a space is a plus
    private fun encode(text: String) = URLEncoder.encode(text, "UTF-8").replace("+", "%20")

    private inline fun ignoreMissingApp(startActivity: () -> Unit) {
        try {
            startActivity()
        } catch (e: ActivityNotFoundException) {
            e.printStackTrace()
        }
    }
}