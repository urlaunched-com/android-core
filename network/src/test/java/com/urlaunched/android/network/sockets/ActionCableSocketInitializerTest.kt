package com.urlaunched.android.network.sockets

import com.urlaunched.android.common.socket.ActionCableSocketEventMessage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class ActionCableSocketInitializerTest {
    @get:Rule
    val server = MockWebServer()

    private val socket = ActionCableSocketInitializer.createGeneralActionCableSocket(
        enableLogging = false,
        coroutineDispatcher = Dispatchers.Default,
        getSocketUrl = { server.url("/cable?token=1").toString() },
        getHeaders = { mapOf("Origin" to "https://example.com") }
    )

    @Test
    fun `socket works with a server that closes the connection`() = runBlocking {
        server.enqueue(MockResponse().withWebSocketUpgrade(ServerListener(message = 1, isClosing = true)))
        server.enqueue(MockResponse().withWebSocketUpgrade(ServerListener(message = 2, isClosing = false)))

        val messages = async(Dispatchers.Default) {
            socket.subscribeToChannel("Chat")
                .filterIsInstance<ActionCableSocketEventMessage.Message<JsonElement>>()
                .take(2)
                .toList()
        }

        assertEquals(
            listOf(JsonPrimitive(1), JsonPrimitive(2)),
            withTimeout(10_000) { messages.await() }.map { it.body }
        )
        val request = server.takeRequest()
        assertEquals("/cable?token=1", request.path)
        assertEquals("https://example.com", request.getHeader("Origin"))
        socket.close()
    }

    private class ServerListener(private val message: Int, private val isClosing: Boolean) : WebSocketListener() {
        override fun onOpen(webSocket: WebSocket, response: Response) {
            webSocket.send("""{"type":"welcome"}""")
        }

        override fun onMessage(webSocket: WebSocket, text: String) {
            if (!text.contains("unsubscribe")) {
                webSocket.send("""{"identifier":"{\"channel\":\"Chat\"}","message":$message}""")
                if (isClosing) webSocket.close(1001, "Server restart")
            }
        }

        override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
            webSocket.close(1000, null)
        }
    }
}