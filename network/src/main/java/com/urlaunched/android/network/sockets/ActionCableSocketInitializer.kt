package com.urlaunched.android.network.sockets

import com.urlaunched.android.network.okhttp.OkHttpInitializer
import kotlinx.coroutines.CoroutineDispatcher
import okhttp3.OkHttpClient

object ActionCableSocketInitializer {
    /** @param getHeaders headers of the connection request, for example `Origin`. They are read before every connection. */
    fun createGeneralActionCableSocket(
        enableLogging: Boolean,
        coroutineDispatcher: CoroutineDispatcher,
        getSocketUrl: suspend () -> String,
        okHttpClient: OkHttpClient? = null,
        getHeaders: suspend () -> Map<String, String> = { emptyMap() }
    ): ActionCableSocket = ActionCableSocket(
        getSocketUrl = getSocketUrl,
        okHttpClient = OkHttpInitializer.createGeneralOkHttpClient(
            enableLogging = enableLogging,
            okHttpClient = okHttpClient
        ),
        coroutineDispatcher = coroutineDispatcher,
        getHeaders = getHeaders
    )
}