package com.urlaunched.android.network.okhttp

import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.util.logging.Handler
import java.util.logging.LogRecord
import java.util.logging.Logger

class OkHttpInitializerTest {
    @get:Rule
    val server = MockWebServer()

    private val logs = StringBuffer()
    private val logger = Logger.getLogger(OkHttpClient::class.java.name)
    private val handler = object : Handler() {
        override fun publish(record: LogRecord) {
            logs.append(record.message).append('\n')
        }

        override fun flush() = Unit
        override fun close() = Unit
    }

    @Before
    fun collectLogs() = logger.addHandler(handler)

    @After
    fun removeHandler() = logger.removeHandler(handler)

    @Test
    fun `credentials are not logged`() {
        execute(enableLogging = true)

        assertTrue(logs.toString(), logs.contains("request body") && logs.contains("response body"))
        assertTrue(logs.toString(), logs.contains("X-Language: uk"))
        assertTrue(logs.toString(), logs.contains("authorization: ██"))
        assertTrue(logs.toString(), logs.contains("page=2"))
        assertFalse(logs.toString(), logs.contains("secret"))
    }

    @Test
    fun `nothing is logged by default`() {
        execute(enableLogging = false)

        assertTrue(logs.toString(), logs.isEmpty())
    }

    private fun execute(enableLogging: Boolean) {
        server.enqueue(MockResponse().addHeader("Set-Cookie", "secret").setBody("response body"))
        val request = Request.Builder()
            .url(server.url("/cable?token=secret&page=2"))
            .header("authorization", "Bearer secret")
            .header("Cookie", "secret")
            .header("X-Language", "uk")
            .post("request body".toRequestBody())
            .build()

        OkHttpInitializer.createGeneralOkHttpClient(enableLogging).newCall(request).execute().close()
    }
}