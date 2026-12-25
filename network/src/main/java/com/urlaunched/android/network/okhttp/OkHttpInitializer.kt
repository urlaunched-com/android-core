package com.urlaunched.android.network.okhttp

import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import java.util.concurrent.TimeUnit

object OkHttpInitializer {
    private const val DEFAULT_TIMEOUT_SECONDS = 60L
    private val SENSITIVE_HEADERS = listOf("Authorization", "Cookie", "Set-Cookie")

    // The address of a web socket often has the token in it
    private val SENSITIVE_QUERY_PARAMS = arrayOf("token", "access_token")

    fun createGeneralOkHttpClient(
        enableLogging: Boolean,
        okHttpClient: OkHttpClient? = null,
        timeoutSeconds: Long = DEFAULT_TIMEOUT_SECONDS,
        vararg interceptors: Interceptor
    ): OkHttpClient {
        val builder = (okHttpClient?.newBuilder() ?: OkHttpClient.Builder())
            .callTimeout(timeoutSeconds, TimeUnit.SECONDS)
            .readTimeout(timeoutSeconds, TimeUnit.SECONDS)
            .writeTimeout(timeoutSeconds, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .apply {
                interceptors.forEach {
                    addInterceptor(it)
                }
            }

        if (enableLogging) {
            val httpLoggingInterceptor = HttpLoggingInterceptor()
            builder.addInterceptor(
                httpLoggingInterceptor.apply {
                    httpLoggingInterceptor.level = HttpLoggingInterceptor.Level.BODY
                    SENSITIVE_HEADERS.forEach(::redactHeader)
                    redactQueryParams(*SENSITIVE_QUERY_PARAMS)
                }
            )
        }

        return builder.build()
    }
}