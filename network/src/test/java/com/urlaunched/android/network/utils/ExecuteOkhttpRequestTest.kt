package com.urlaunched.android.network.utils

import com.urlaunched.android.common.response.ErrorCodes
import com.urlaunched.android.common.response.ErrorData
import com.urlaunched.android.common.response.Response
import com.urlaunched.android.network.CrashlyticsRule
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.Call
import okhttp3.MediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.ResponseBody
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import okio.Buffer
import okio.BufferedSink
import okio.ForwardingSource
import okio.buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.util.concurrent.TimeUnit

class ExecuteOkhttpRequestTest {
    @get:Rule
    val server = MockWebServer()

    @get:Rule
    val crashlytics = CrashlyticsRule()

    private var requestThread: Thread? = null
    private val client = OkHttpClient.Builder()
        .addInterceptor { chain ->
            requestThread = Thread.currentThread()
            chain.proceed(chain.request())
        }
        .build()

    @Test
    fun `successful response has no data`() {
        server.enqueue(MockResponse().setBody("ignored"))

        assertEquals(Response.Success(Unit), runBlocking { executeOkhttpRequest { newCall() } })
    }

    @Test
    fun `error keeps the HTTP code`() {
        server.enqueue(MockResponse().setStatus("HTTP/1.1 403 Forbidden").setBody("<Error>signature</Error>"))
        server.enqueue(MockResponse().setStatus("HTTP/1.1 503 "))

        assertEquals(
            Response.Error<Unit>(ErrorData(code = 403, message = "Forbidden")),
            runBlocking { executeOkhttpRequest { newCall() } }
        )
        assertEquals(
            Response.Error<Unit>(ErrorData(code = 503, message = "503")),
            runBlocking { executeOkhttpRequest { newCall() } }
        )
    }

    @Test
    fun `response is closed`() {
        listOf(200, 500).forEach { code ->
            var isClosed = false
            val source = object : ForwardingSource(Buffer().writeUtf8("body")) {
                override fun close() {
                    isClosed = true
                }
            }.buffer()
            val body = object : ResponseBody() {
                override fun contentType(): MediaType? = null
                override fun contentLength() = -1L
                override fun source() = source
            }
            val response = okhttp3.Response.Builder()
                .request(Request.Builder().url(server.url("/")).build())
                .protocol(Protocol.HTTP_1_1)
                .code(code)
                .message("message")
                .body(body)
                .build()
            val call = mockk<Call> { every { execute() } returns response }

            runBlocking { executeOkhttpRequest { call } }

            assertTrue(isClosed)
        }
    }

    @Test
    fun `request does not block the thread of the caller`() {
        server.enqueue(MockResponse())

        runBlocking { executeOkhttpRequest { newCall() } }

        assertNotEquals(Thread.currentThread(), requestThread)
    }

    @Test
    fun `call is cancelled with the coroutine`() = runBlocking {
        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE))
        val call = newCall()
        var response: Response<Unit>? = null

        val job = launch(Dispatchers.Default) { response = executeOkhttpRequest { call } }
        server.takeRequest(5, TimeUnit.SECONDS)
        withTimeout(5_000) { job.cancelAndJoin() }

        assertTrue(call.isCanceled())
        assertEquals(null, response)
        assertEquals(emptyList<Throwable>(), crashlytics.exceptions)
    }

    @Test
    fun `call cancelled by somebody else is an error`() = runBlocking {
        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE))
        val call = newCall()

        val response = async(Dispatchers.Default) { executeOkhttpRequest { call } }
        server.takeRequest(5, TimeUnit.SECONDS)
        call.cancel()

        assertEquals(ErrorCodes.INTERNET_CONNECTION_ERROR, (response.await() as Response.Error).error.code)
    }

    @Test
    fun `problem of the request body is an error`() {
        server.enqueue(MockResponse())
        val body = object : RequestBody() {
            override fun contentType(): MediaType? = null
            override fun writeTo(sink: BufferedSink) = throw SecurityException("No access to the file")
        }

        val response = runBlocking { executeOkhttpRequest { newCall(body) } }

        assertEquals(ErrorCodes.UNKNOWN_ERROR, (response as Response.Error).error.code)
    }

    @Test(expected = CancellationException::class)
    fun `cancellation is rethrown`() {
        runBlocking { executeOkhttpRequest { throw CancellationException("cancelled") } }
    }

    private fun newCall(body: RequestBody? = null): Call {
        val request = Request.Builder().url(server.url("/"))
        body?.let(request::put)

        return client.newCall(request.build())
    }
}