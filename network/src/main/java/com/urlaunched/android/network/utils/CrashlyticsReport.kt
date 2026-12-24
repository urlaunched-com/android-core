package com.urlaunched.android.network.utils

import com.google.firebase.crashlytics.FirebaseCrashlytics
import kotlinx.serialization.SerializationException

// Names of the fields and indexes only, a key of a map is a part of the response
private val JSON_PATH_REGEX = Regex("""at path:? (\$(?:\.\w+|\[\d+])*)""")

internal val SerializationException.jsonPath: String?
    get() = message?.let(JSON_PATH_REGEX::find)?.groupValues?.get(1)

internal fun reportToCrashlytics(exception: Exception) {
    // An app without Crashlytics has to get the response too
    runCatching { FirebaseCrashlytics.getInstance().recordException(ReportedException(exception)) }
}

/**
 * The message and the cause of [exception] can hold personal data, for example a JSON error has a part of the response,
 * so only its class, the JSON path and the stack trace are reported.
 */
private class ReportedException(exception: Exception) :
    Exception(
        listOfNotNull(exception.javaClass.name, (exception as? SerializationException)?.jsonPath).joinToString(" at ")
    ) {
    init {
        stackTrace = exception.stackTrace
    }
}