package com.urlaunched.android.network.utils

import com.google.firebase.crashlytics.FirebaseCrashlytics
import com.urlaunched.android.common.response.ErrorCodes
import com.urlaunched.android.common.response.ErrorData
import com.urlaunched.android.common.response.Response
import com.urlaunched.android.network.CrashlyticsRule
import com.urlaunched.android.network.retrofit.RetrofitInitializer
import io.mockk.every
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.Serializable
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import retrofit2.http.GET
import java.io.FileNotFoundException
import java.io.IOException
import java.io.InterruptedIOException
import java.net.ConnectException
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLHandshakeException
import retrofit2.Response as RetrofitResponse

class ExecuteRequestTest {
    @get:Rule
    val server = MockWebServer()

    @get:Rule
    val crashlytics = CrashlyticsRule()

    private val api by lazy {
        RetrofitInitializer
            .createGeneralRetrofitClient(baseUrl = server.url("/").toString(), enableLogging = false)
            .create(TestApi::class.java)
    }

    @Test
    fun `every connection problem is a connection error and is not reported`() {
        val exceptions = listOf(
            SocketTimeoutException("timeout"),
            UnknownHostException("Unable to resolve host"),
            ConnectException("Failed to connect"),
            InterruptedIOException("timeout"),
            SocketException("Connection reset"),
            SSLHandshakeException("Certificate expired"),
            IOException("unexpected end of stream")
        )

        exceptions.forEach { exception ->
            val error = runBlocking { executeRequest<User> { throw exception } }.requireError()

            assertEquals(exception.toString(), ErrorCodes.INTERNET_CONNECTION_ERROR, error.code)
            assertEquals(exception.message, error.message)
        }
        assertEquals(emptyList<Throwable>(), crashlytics.exceptions)
    }

    @Test
    fun `an unreadable file is not a connection error`() {
        val error = runBlocking { executeRequest<User> { throw FileNotFoundException("photo.jpg") } }.requireError()

        assertEquals(ErrorCodes.UNKNOWN_ERROR, error.code)
        assertEquals(1, crashlytics.exceptions.size)
    }

    @Test
    fun `cancellation is rethrown`() {
        assertThrows(CancellationException::class.java) {
            runBlocking { executeRequest<User> { throw CancellationException("cancelled") } }
        }
        assertEquals(emptyList<Throwable>(), crashlytics.exceptions)
    }

    @Test
    fun `validation errors are joined with their keys`() {
        val error = getUserError(
            MockResponse()
                .setResponseCode(422)
                .setBody("""{"errors":{"email":["is invalid","is taken"],"name":["is empty"]},"meta":{"a":"b"},"code":7}""")
        )

        assertEquals(
            ErrorData(
                code = 422,
                message = "email: is invalid\nemail: is taken\nname: is empty",
                errorKeys = listOf("email", "name")
            ),
            error
        )
    }

    @Test
    fun `text of a validation error is not changed`() {
        val error = getUserError(
            MockResponse()
                .setResponseCode(422)
                .setBody("""{"errors":{"photos":[],"title":["\"Best\" is\nreserved"]},"message":"Say \"hi\""}""")
        )

        assertEquals("title: \"Best\" is\nreserved\nmessage: Say \"hi\"", error.message)
        assertEquals(listOf("photos", "title"), error.errorKeys)
    }

    @Test
    fun `validation error without a JSON object keeps the code`() {
        listOf("<html>Unprocessable</html>", """["is invalid"]""", "\"is invalid\"", "").forEach { body ->
            val error = getUserError(MockResponse().setStatus("HTTP/1.1 422 Unprocessable Entity").setBody(body))

            assertEquals(body, ErrorData(code = 422, message = "Unprocessable Entity"), error)
        }
        assertEquals(emptyList<Throwable>(), crashlytics.exceptions)
    }

    @Test
    fun `body of other errors is not shown`() {
        val response = MockResponse().setStatus("HTTP/1.1 500 Server Error").setBody("""{"trace":"secret"}""")

        assertEquals(ErrorData(code = 500, message = "Server Error"), getUserError(response))
        assertEquals(ErrorData(code = 500, message = "500"), getUserError(response.clone().setStatus("HTTP/1.1 500 ")))
    }

    @Test
    fun `personal data of a wrong response is not reported and not shown`() {
        val error = getUserError(
            MockResponse().setBody("""{"email":"jane@example.com","address":{"cities":["Kyiv",{"name":"Lviv"}]}}""")
        )
        val reported = crashlytics.exceptions.single()

        assertEquals(ErrorCodes.JSON_VALIDATION_ERROR, error.code)
        assertTrue(error.message, error.message.orEmpty().contains("$.address.cities[1]"))
        assertTrue(reported.message, reported.message.orEmpty().contains("JsonDecodingException"))
        assertTrue(reported.message, reported.message.orEmpty().endsWith("$.address.cities[1]"))
        listOf(error.message, reported.stackTraceToString()).forEach { text ->
            assertFalse(text, text.orEmpty().contains("jane") || text.orEmpty().contains("Lviv"))
        }
    }

    @Test
    fun `path of a missing field is reported`() {
        getUserError(MockResponse().setBody("""{"address":{"cities":[]}}"""))

        assertTrue(crashlytics.exceptions.single().message.orEmpty().endsWith("MissingFieldException at $"))
    }

    @Test
    fun `keys of a map are not reported`() {
        server.enqueue(MockResponse().setBody("""{"ages":{"jane@example.com":"unknown"}}"""))
        val error = runBlocking { executeRequest { api.getAges() } }.requireError()
        val reported = crashlytics.exceptions.single()

        assertTrue(reported.message, reported.message.orEmpty().endsWith("$.ages"))
        listOf(error.message, reported.stackTraceToString()).forEach { text ->
            assertFalse(text, text.orEmpty().contains("jane") || text.orEmpty().contains("unknown"))
        }
    }

    @Test
    fun `reported exception has the class name and the stack trace only`() {
        val exception = IllegalStateException("jane@example.com", RuntimeException("+380000000000"))

        val error = runBlocking { executeRequest<User> { throw exception } }.requireError()
        val reported = crashlytics.exceptions.single()

        assertEquals(ErrorCodes.UNKNOWN_ERROR, error.code)
        assertEquals("java.lang.IllegalStateException", reported.message)
        assertArrayEquals(exception.stackTrace, reported.stackTrace)
        assertNull(reported.cause)
        assertEquals(0, reported.suppressed.size)
    }

    @Test
    fun `request works without Crashlytics`() {
        every { FirebaseCrashlytics.getInstance() } throws IllegalStateException("FirebaseApp is not initialized")

        val error = getUserError(MockResponse().setBody("[]"))

        assertEquals(ErrorCodes.JSON_VALIDATION_ERROR, error.code)
    }

    @Test
    fun `Unit does not need a body`() {
        listOf(
            MockResponse().setResponseCode(200).setBody("""{"email":"new"}"""),
            MockResponse().setResponseCode(200),
            MockResponse().setResponseCode(204)
        ).forEach { response ->
            server.enqueue(response)
            assertEquals(Response.Success(Unit), runBlocking { executeRequest { api.updateUser() } })
        }
        assertEquals(emptyList<Throwable>(), crashlytics.exceptions)
    }

    @Test
    fun `Unit does not need a body when the token is in the headers`() {
        server.enqueue(MockResponse().setResponseCode(204).setHeader("Authorization", "token"))

        val response = runBlocking { executeRequestAndGetAuthToken { api.updateUser() } }

        assertEquals(Response.Success(Unit to AuthTokenWithResponseCode("token", 204)), response)
    }

    @Test
    fun `missing body is a clear error when it is required`() {
        val error = getUserError(MockResponse().setResponseCode(204))

        assertEquals(ErrorCodes.JSON_VALIDATION_ERROR, error.code)
        assertTrue(error.message, error.message.orEmpty().contains("204"))
        assertEquals(1, crashlytics.exceptions.size)

        val emptyError = getUserError(MockResponse().setResponseCode(200))

        assertEquals(ErrorCodes.JSON_VALIDATION_ERROR, emptyError.code)
    }

    private fun getUserError(response: MockResponse): ErrorData {
        server.enqueue(response)
        return runBlocking { executeRequest { api.getUser() } }.requireError()
    }

    private fun Response<*>.requireError() = (this as Response.Error).error

    internal interface TestApi {
        @GET("user")
        suspend fun getUser(): RetrofitResponse<User>

        @GET("ages")
        suspend fun getAges(): RetrofitResponse<Ages>

        @GET("user")
        suspend fun updateUser(): RetrofitResponse<Unit>
    }

    @Serializable
    internal data class User(val email: String, val address: Address)

    @Serializable
    internal data class Address(val cities: List<String>)

    @Serializable
    internal data class Ages(val ages: Map<String, Int>)
}