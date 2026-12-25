package com.urlaunched.android.remoteconfig.basehandler

import android.util.Log
import com.google.android.gms.tasks.OnCompleteListener
import com.google.android.gms.tasks.Task
import com.google.firebase.Firebase
import com.google.firebase.remoteconfig.FirebaseRemoteConfig
import com.google.firebase.remoteconfig.remoteConfig
import com.urlaunched.android.remoteconfig.data.RemoteConfig
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkAll
import kotlinx.serialization.Serializable
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.IOException
import java.util.concurrent.CancellationException

class BaseRemoteConfigHandlerTest {
    private val config = mockk<FirebaseRemoteConfig>()
    private val logs = mutableListOf<String>()
    private val handler = Handler()

    @Before
    fun setUp() {
        mockkStatic("com.google.firebase.remoteconfig.RemoteConfigKt")
        every { Firebase.remoteConfig } returns config
        mockkStatic(Log::class)
        every { Log.e(any(), any()) } answers {
            logs += secondArg<String>()
            0
        }
    }

    @After
    fun tearDown() = unmockkAll()

    @Test
    fun `reason of a failed fetch is passed to the app`() {
        val exception = IOException("No connection")

        assertEquals(exception, fetch { every { it.exception } returns exception })
    }

    @Test
    fun `cancelled fetch is an error too`() {
        val error = fetch { every { it.exception } returns null }

        assertTrue("$error", error is CancellationException)
    }

    @Test
    fun `values of every type are read`() {
        every { config.getString(KEY) } returns "text"
        every { config.getBoolean(KEY) } returns true
        every { config.getLong(KEY) } returns 7
        every { config.getDouble(KEY) } returns 1.5

        assertEquals("text", handler.readString())
        assertEquals(true, handler.readBoolean())
        assertEquals(7L, handler.readLong())
        assertEquals(7, handler.readInt())
        assertEquals(1.5, handler.readDouble())
        assertEquals(1.5f, handler.readFloat())
        assertEquals(emptyList<String>(), logs)
    }

    @Test
    fun `JSON value is read`() {
        every { config.getString(KEY) } returns """{"version":"1.0"}"""

        assertEquals(Update(version = "1.0"), handler.readUpdate())
    }

    @Test
    fun `new keys of a JSON value are ignored`() {
        every { config.getString(KEY) } returns """{"version":"1.0","isRequired":true}"""

        assertEquals(Update(version = "1.0"), handler.readUpdate())
    }

    @Test
    fun `list is read`() {
        every { config.getString(KEY) } returns """["1.0","2.0"]"""

        assertEquals(listOf("1.0", "2.0"), handler.readList())
    }

    @Test
    fun `value that is not set is null and is not a problem`() {
        every { config.getString(KEY) } returns ""

        assertNull(handler.readUpdate())
        assertEquals(emptyList<String>(), logs)
    }

    @Test
    fun `wrong JSON is logged without the value`() {
        every { config.getString(KEY) } returns """{"secret":"""

        assertNull(handler.readUpdate())
        assertTrue(logs.toString(), logs.single().contains(KEY))
        assertFalse(logs.toString(), logs.single().contains("secret"))
    }

    @Test
    fun `wrong JSON is null when the log does not work`() {
        every { Log.e(any(), any()) } throws RuntimeException("Method e in android.util.Log not mocked")
        every { config.getString(KEY) } returns "wrong"

        assertNull(handler.readUpdate())
    }

    private fun fetch(setResult: (Task<Boolean>) -> Unit): Exception? {
        val task = mockk<Task<Boolean>> {
            every { isSuccessful } returns false
            every { addOnCompleteListener(any()) } answers {
                firstArg<OnCompleteListener<Boolean>>().onComplete(this@mockk)
                this@mockk
            }
        }
        setResult(task)
        every { config.fetchAndActivate() } returns task
        var error: Exception? = null

        handler.fetchAndActivate(onSuccess = { throw AssertionError("The fetch has failed") }, onError = { error = it })

        return error
    }

    private class Handler : BaseRemoteConfigHandler(isDebug = false) {
        private val param = object : RemoteConfig {
            override val key = KEY
        }

        fun readString() = read<String?>(param)
        fun readBoolean() = read<Boolean>(param)
        fun readLong() = read<Long>(param)
        fun readInt() = read<Int?>(param)
        fun readDouble() = read<Double>(param)
        fun readFloat() = read<Float>(param)
        fun readUpdate() = read<Update>(param)
        fun readList() = read<List<String>>(param)
    }

    @Serializable
    data class Update(val version: String)

    private companion object {
        const val KEY = "update"
    }
}