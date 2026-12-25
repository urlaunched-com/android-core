package com.urlaunched.android.network.sockets

import com.urlaunched.android.network.okhttp.OkHttpInitializer
import kotlinx.coroutines.CoroutineDispatcher
import okhttp3.OkHttpClient

object ActionCableSocketInitializer {
    /**
     * @param getHeaders headers of the connection request, for example `Origin`. They are read before every connection.
     * @param keepConnectionMillis how long the connection stays open after the last subscriber. Use it only for a socket
     * whose url and headers do not depend on the signed-in user, otherwise the next user gets the connection of the
     * previous one. By default the connection is closed with the last subscriber.
     */
    fun createGeneralActionCableSocket(
        enableLogging: Boolean,
        coroutineDispatcher: CoroutineDispatcher,
        getSocketUrl: suspend () -> String,
        okHttpClient: OkHttpClient? = null,
        getHeaders: suspend () -> Map<String, String> = { emptyMap() },
        keepConnectionMillis: Long = 0
    ): ActionCableSocket = ActionCableSocket(
        getSocketUrl = getSocketUrl,
        okHttpClient = OkHttpInitializer.createGeneralOkHttpClient(
            enableLogging = enableLogging,
            okHttpClient = okHttpClient
        ),
        coroutineDispatcher = coroutineDispatcher,
        getHeaders = getHeaders,
        keepConnectionMillis = keepConnectionMillis
    )
}