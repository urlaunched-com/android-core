package com.urlaunched.android.network.utils

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Response

/**
 * Executes the call and reads its response in [block] on [Dispatchers.IO]. The call is cancelled with the coroutine and
 * the response is closed after [block].
 */
suspend fun <T> Call.executeCancellable(block: (Response) -> T): T = withContext(Dispatchers.IO) {
    suspendCancellableCoroutine { continuation ->
        continuation.invokeOnCancellation { cancel() }
        // Not enqueue(), because there an exception of the request body crashes the app if it isn't an IOException
        continuation.resumeWith(runCatching { execute().use(block) })
    }
}