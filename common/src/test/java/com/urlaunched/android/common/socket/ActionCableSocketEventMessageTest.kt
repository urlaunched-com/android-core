package com.urlaunched.android.common.socket

import kotlinx.coroutines.CancellationException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class ActionCableSocketEventMessageTest {
    private val message = ActionCableSocketEventMessage.Message(identifier = "Chat", body = 1)

    @Test
    fun `body is converted`() {
        val event = message.map { body -> "body $body" }

        assertEquals(ActionCableSocketEventMessage.Message(identifier = "Chat", body = "body 1"), event)
    }

    @Test
    fun `problem of the conversion is an error event`() {
        val exception = IllegalStateException("wrong body")

        val event = message.map<Int, String> { throw exception }

        assertEquals(ActionCableSocketEventMessage.Error<String>(exception), event)
    }

    @Test
    fun `cancellation is not an error event`() {
        assertThrows(CancellationException::class.java) {
            message.map<Int, String> { throw CancellationException("cancelled") }
        }
    }
}