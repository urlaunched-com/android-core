package com.urlaunched.android.network.sockets

import com.urlaunched.android.common.socket.ActionCableSocketEventMessage
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.time.Instant
import java.util.concurrent.CopyOnWriteArrayList

@OptIn(ExperimentalCoroutinesApi::class)
class ActionCableSocketTest {
    private val webSockets = CopyOnWriteArrayList<FakeWebSocket>()
    private val connectionTimes = CopyOnWriteArrayList<Long>()
    private var getSocketUrl: suspend () -> String = { "https://example.com/cable" }
    private var getHeaders: suspend () -> Map<String, String> = { emptyMap() }

    @Test
    fun `subscribes to the channel after the welcome message`() = runTest {
        val events = collectEvents(CHAT)

        assertEquals(emptyList<String>(), webSockets.single().commands)
        webSockets.single().receiveWelcome()
        webSockets.single().receive("""{"type":"confirm_subscription","identifier":$CHAT_IDENTIFIER_JSON}""")
        webSockets.single().receive("""{"identifier":$CHAT_IDENTIFIER_JSON,"message":"hello"}""")
        webSockets.single().receive("""{"identifier":"other","message":"hello"}""")
        runCurrent()

        assertEquals(listOf("subscribe $CHAT_IDENTIFIER"), webSockets.single().commands)
        assertEquals(
            listOf("Connected", "Subscribed $CHAT_IDENTIFIER", "Message $CHAT_IDENTIFIER \"hello\""),
            events
        )
    }

    @Test
    fun `events keep their order`() = runBlocking {
        val count = 5_000
        val socket = createSocket(Dispatchers.Default)
        val messages = mutableListOf<JsonElement?>()

        val job = launch(Dispatchers.Default) {
            socket.subscribeToChannel(CHAT)
                .filterIsInstance<ActionCableSocketEventMessage.Message<JsonElement>>()
                .take(count)
                .toList()
                .mapTo(messages) { it.body }
        }
        while (webSockets.isEmpty()) delay(1)
        webSockets.single().receiveWelcome()
        repeat(count) { index ->
            webSockets.single().receive("""{"identifier":$CHAT_IDENTIFIER_JSON,"message":$index}""")
        }
        withTimeout(10_000) { job.join() }

        assertEquals(List(count) { JsonPrimitive(it).toString() }, messages.map { it.toString() })
    }

    @Test
    fun `subscriptions from different threads do not break each other`() = runBlocking {
        val socket = createSocket(Dispatchers.Default)
        val keepConnection = launch(Dispatchers.Default) { socket.subscribeToChannel(CHAT).collect {} }
        while (webSockets.isEmpty()) delay(1)
        webSockets.single().receiveWelcome()

        withTimeout(30_000) {
            coroutineScope {
                repeat(8) { worker ->
                    launch(Dispatchers.Default) {
                        repeat(500) { socket.subscribeToChannel("Room$worker-$it").first() }
                    }
                }
            }
        }
        keepConnection.cancel()

        val commands = webSockets.single().commands.filter { it.contains("Room") }.groupBy { it.substringAfter(" ") }
        assertEquals(8 * 500, commands.size)
        commands.forEach { (identifier, channelCommands) ->
            assertEquals(listOf("subscribe $identifier", "unsubscribe $identifier"), channelCommands)
        }
    }

    @Test
    fun `later subscription uses the open connection`() = runTest {
        val socket = createSocket()
        collectEvents(CHAT, socket)
        webSockets.single().receiveWelcome()
        runCurrent()

        val events = collectEvents("Notifications", socket)

        assertEquals(1, webSockets.size)
        assertEquals("""subscribe {"channel":"Notifications"}""", webSockets.single().commands.last())
        assertEquals(listOf("Connected"), events)
    }

    @Test
    fun `channel is left with its last subscriber`() = runTest {
        val socket = createSocket()
        val first = launchSubscription(socket)
        val second = launchSubscription(socket)
        launchSubscription(socket, "Notifications")
        webSockets.single().receiveWelcome()
        runCurrent()

        first.cancel()
        runCurrent()
        assertFalse(webSockets.single().commands.any { it.startsWith("unsubscribe") })

        second.cancel()
        runCurrent()
        assertEquals("unsubscribe $CHAT_IDENTIFIER", webSockets.single().commands.last())
        assertEquals(1, webSockets.single().commands.count { it == "subscribe $CHAT_IDENTIFIER" })
    }

    @Test
    fun `connects again after a connection error`() = runTest {
        val events = collectEvents(CHAT)
        webSockets.last().receiveWelcome()
        webSockets.last().fail()
        advanceTimeBy(ONE_SECOND)

        assertEquals(2, webSockets.size)
        webSockets.last().receiveWelcome()
        runCurrent()

        assertEquals(listOf("subscribe $CHAT_IDENTIFIER"), webSockets.last().commands)
        assertEquals(listOf("Connected", "Connected"), events)
    }

    @Test
    fun `successful connection resets the retries`() = runTest {
        val events = collectEvents(CHAT)

        repeat(25) {
            webSockets.last().receiveWelcome()
            webSockets.last().fail()
            advanceTimeBy(ONE_SECOND)
        }

        assertEquals(26, webSockets.size)
        assertEquals(List(25) { "Connected" }, events)
    }

    @Test
    fun `retries do not stop and their delay grows to a limit`() = runTest {
        val events = collectEvents(CHAT)

        repeat(100) {
            webSockets.last().fail()
            advanceTimeBy(ONE_MINUTE)
        }

        assertEquals(101, webSockets.size)
        assertEquals("reported once", listOf("Error"), events)

        // The fake connection fails at the start of a minute
        val delays = connectionTimes.drop(1).map { it % ONE_MINUTE }
        assertEquals(delays.sorted(), delays)
        assertTrue(delays.first() in 1..ONE_SECOND)
        assertEquals(30_000L, delays.last())

        webSockets.last().receiveWelcome()
        runCurrent()
        assertEquals(listOf("Error", "Connected"), events)
    }

    @Test
    fun `problem with the url is reported at once and does not stop the socket`() = runTest {
        var isTokenReady = false
        getSocketUrl = { if (isTokenReady) "https://example.com" else throw IllegalStateException("no token") }
        val events = collectEvents(CHAT)

        assertEquals(listOf("Error"), events)
        isTokenReady = true
        advanceTimeBy(ONE_MINUTE)

        assertEquals(1, webSockets.size)
        assertEquals(listOf("Error"), events)
    }

    @Test
    fun `connection can be kept for a short pause between subscribers`() = runTest {
        val socket = createSocket(keepConnectionMillis = ONE_SECOND)
        launchSubscription(socket).cancel()
        advanceTimeBy(ONE_SECOND / 2)
        val subscription = launchSubscription(socket)

        assertEquals(1, webSockets.size)
        assertFalse(webSockets.single().isClosed)

        subscription.cancel()
        advanceTimeBy(2 * ONE_SECOND)
        assertTrue(webSockets.single().isClosed)

        launchSubscription(socket)
        assertEquals(2, webSockets.size)
    }

    @Test
    fun `connection ends with the last subscriber`() = runTest {
        val socket = createSocket()
        launchSubscription(socket).cancel()
        runCurrent()
        assertTrue(webSockets.single().isClosed)

        launchSubscription(socket)
        assertEquals(2, webSockets.size)
    }

    @Test
    fun `new user gets a new connection`() = runTest {
        val user = MutableStateFlow(1)
        getSocketUrl = { "https://example.com/cable?user=${user.value}" }
        getHeaders = { mapOf("X-User" to user.value.toString()) }
        val socket = createSocket()
        val events = mutableListOf<String>()
        backgroundScope.launch {
            user.flatMapLatest { socket.subscribeToChannel("User$it") }.collect { events += it.toText() }
        }
        runCurrent()
        webSockets.last().receiveWelcome()
        runCurrent()

        user.value = 2
        runCurrent()
        assertEquals(2, webSockets.size)
        webSockets.last().receiveWelcome()
        runCurrent()

        assertTrue(webSockets.first().isClosed)
        assertEquals("2", webSockets.last().request.url.queryParameter("user"))
        assertEquals("2", webSockets.last().request.header("X-User"))
        assertEquals(listOf("""subscribe {"channel":"User2"}"""), webSockets.last().commands)
        assertEquals(listOf("Connected", "Connected"), events)
    }

    @Test
    fun `new user never gets the connection of the previous one`() = runBlocking {
        val user = MutableStateFlow(0)
        getSocketUrl = { "https://example.com/cable?user=${user.value}" }
        val socket = createSocket(Dispatchers.Default)
        val subscription = launch(Dispatchers.Default) {
            user.flatMapLatest { socket.subscribeToChannel("User$it") }.collect {}
        }

        repeat(300) { id ->
            user.value = id
            // A user who joined the connection of the previous one never gets an own one
            val webSocket = withTimeoutOrNull(10_000) {
                while (webSockets.lastOrNull()?.request?.url?.queryParameter("user") != id.toString()) delay(1)
                webSockets.last()
            }
            assertNotNull("User $id has no connection", webSocket)
            webSocket?.receiveWelcome()
        }
        subscription.cancel()

        webSockets.forEach { webSocket ->
            val channel = "User${webSocket.request.url.queryParameter("user")}\""
            assertTrue(webSocket.commands.toString(), webSocket.commands.all { it.contains(channel) })
        }
    }

    @Test
    fun `late message of a replaced connection does not change the new one`() = runTest {
        val socket = createSocket()
        collectEvents(CHAT, socket)
        webSockets.first().receiveWelcome()
        webSockets.first().closeByServer()
        advanceTimeBy(ONE_SECOND)
        webSockets.last().receiveWelcome()
        webSockets.first().receive("""{"type":"disconnect","reason":"unauthorized","reconnect":false}""")
        runCurrent()

        val events = collectEvents("Notifications", socket)

        assertEquals(2, webSockets.size)
        assertEquals("""subscribe {"channel":"Notifications"}""", webSockets.last().commands.last())
        assertEquals(listOf("Connected"), events)
    }

    @Test
    fun `connects again when the server closes the connection`() = runTest {
        collectEvents(CHAT)
        webSockets.last().receiveWelcome()
        webSockets.last().closeByServer()
        advanceTimeBy(ONE_SECOND)

        assertEquals(2, webSockets.size)
        assertTrue(webSockets.first().isClosed)
    }

    @Test
    fun `connects again when the server asks for it`() = runTest {
        val events = collectEvents(CHAT)
        webSockets.last().receiveWelcome()
        webSockets.last().receive("""{"type":"disconnect","reason":"server_restart","reconnect":true}""")
        advanceTimeBy(ONE_SECOND)

        assertEquals(2, webSockets.size)
        assertEquals(listOf("Connected"), events)
    }

    @Test
    fun `waits for a new subscription when the server refuses to reconnect`() = runTest {
        val socket = createSocket()
        val events = collectEvents(CHAT, socket)
        webSockets.last().receiveWelcome()
        webSockets.last().receive("""{"type":"disconnect","reason":"unauthorized","reconnect":false}""")
        advanceTimeBy(ONE_MINUTE)

        assertEquals(1, webSockets.size)
        assertEquals(listOf("Connected", "Disconnected unauthorized"), events)

        val newEvents = collectEvents("Notifications", socket)
        assertEquals(2, webSockets.size)
        webSockets.last().receiveWelcome()
        runCurrent()

        assertEquals(listOf("Connected"), newEvents)
        assertEquals(
            setOf("subscribe $CHAT_IDENTIFIER", """subscribe {"channel":"Notifications"}"""),
            webSockets.last().commands.toSet()
        )
    }

    @Test
    fun `subscribing again right after the refusal opens a new connection`() = runTest {
        val socket = createSocket()
        backgroundScope.launch(StandardTestDispatcher(testScheduler)) {
            while (true) {
                socket.subscribeToChannel(CHAT).first { it is ActionCableSocketEventMessage.Disconnected }
            }
        }
        runCurrent()
        webSockets.last().receiveWelcome()
        webSockets.last().receive("""{"type":"disconnect","reason":"unauthorized","reconnect":false}""")
        runCurrent()

        assertEquals(2, webSockets.size)
    }

    @Test
    fun `connection without pings is stale`() = runTest {
        mockkStatic(Instant::class)
        try {
            val scheduler = testScheduler
            every { Instant.now() } answers { mockk { every { toEpochMilli() } returns scheduler.currentTime } }
            collectEvents(CHAT)
            webSockets.last().open()
            webSockets.last().receiveWelcome()
            repeat(5) {
                advanceTimeBy(3 * ONE_SECOND)
                webSockets.last().receive("""{"type":"ping","message":1}""")
            }
            assertEquals(1, webSockets.size)

            advanceTimeBy(8 * ONE_SECOND)
            assertEquals(2, webSockets.size)

            webSockets.last().open()
            webSockets.last().receiveWelcome()
            advanceTimeBy(8 * ONE_SECOND)
            assertEquals(3, webSockets.size)
        } finally {
            unmockkStatic(Instant::class)
        }
    }

    @Test
    fun `unknown message is reported and does not close the connection`() = runTest {
        val events = collectEvents(CHAT)
        webSockets.last().receiveWelcome()
        webSockets.last().receive("not a json")
        advanceTimeBy(ONE_MINUTE)

        assertEquals(listOf("Connected", "Error"), events)
        assertEquals(1, webSockets.size)
    }

    @Test
    fun `headers are read before every connection`() = runTest {
        var origin = "https://first.example.com"
        getHeaders = { mapOf("Origin" to origin) }
        collectEvents(CHAT)
        origin = "https://second.example.com"
        webSockets.last().fail()
        advanceTimeBy(ONE_SECOND)

        assertEquals(
            listOf("https://first.example.com", "https://second.example.com"),
            webSockets.map { it.request.header("Origin") }
        )
    }

    @Test
    fun `closed socket does not connect again`() = runTest {
        val socket = createSocket()
        launchSubscription(socket)
        webSockets.last().receiveWelcome()

        socket.close()
        advanceTimeBy(ONE_MINUTE)
        launchSubscription(socket, "Notifications")

        assertEquals(1, webSockets.size)
        assertTrue(webSockets.single().isClosed)
    }

    private fun TestScope.createSocket(keepConnectionMillis: Long = 0) = createSocket(
        dispatcher = StandardTestDispatcher(testScheduler),
        keepConnectionMillis = keepConnectionMillis,
        currentTime = { currentTime }
    )

    private fun createSocket(
        dispatcher: CoroutineDispatcher,
        keepConnectionMillis: Long = 0,
        currentTime: () -> Long = { 0 }
    ): ActionCableSocket {
        val client = mockk<OkHttpClient> {
            every { newWebSocket(any(), any()) } answers {
                connectionTimes += currentTime()
                FakeWebSocket(firstArg(), secondArg()).also(webSockets::add)
            }
        }

        return ActionCableSocket(
            getSocketUrl = { getSocketUrl() },
            okHttpClient = client,
            coroutineDispatcher = dispatcher,
            getHeaders = { getHeaders() },
            keepConnectionMillis = keepConnectionMillis
        )
    }

    private fun TestScope.launchSubscription(socket: ActionCableSocket, channel: String = CHAT): Job {
        val job = backgroundScope.launch { socket.subscribeToChannel(channel).collect {} }
        runCurrent()

        return job
    }

    private fun TestScope.collectEvents(channel: String, socket: ActionCableSocket = createSocket()): List<String> {
        val events = mutableListOf<String>()
        backgroundScope.launch { socket.subscribeToChannel(channel).collect { events += it.toText() } }
        runCurrent()

        return events
    }

    private fun ActionCableSocketEventMessage<JsonElement>.toText() = when (this) {
        is ActionCableSocketEventMessage.Connected -> "Connected"
        is ActionCableSocketEventMessage.Disconnected -> "Disconnected $reason"
        is ActionCableSocketEventMessage.Error -> "Error"
        is ActionCableSocketEventMessage.Message -> "Message $identifier $body"
        is ActionCableSocketEventMessage.Subscribed -> "Subscribed $identifier"
        is ActionCableSocketEventMessage.SubscriptionRejected -> "Rejected $identifier"
    }

    private class FakeWebSocket(val request: Request, private val listener: WebSocketListener) : WebSocket {
        val commands = CopyOnWriteArrayList<String>()

        @Volatile
        var isClosed = false

        fun open() = listener.onOpen(this, mockk<Response>())

        fun receiveWelcome() = receive("""{"type":"welcome"}""")

        fun receive(text: String) = listener.onMessage(this, text)

        fun fail() = listener.onFailure(this, IOException("Connection reset"), null)

        fun closeByServer() = listener.onClosing(this, 1001, "")

        override fun send(text: String): Boolean {
            val identifier = text.substringAfter("\"identifier\":\"").substringBefore("\",\"command\"").replace("\\", "")
            commands += "${text.substringAfter("\"command\":\"").substringBefore("\"")} $identifier"
            return true
        }

        override fun close(code: Int, reason: String?): Boolean {
            isClosed = true
            return true
        }

        override fun cancel() {
            isClosed = true
        }

        override fun request() = request
        override fun queueSize() = 0L
        override fun send(bytes: ByteString) = true
    }

    private companion object {
        const val CHAT = "Chat"
        const val CHAT_IDENTIFIER = """{"channel":"Chat"}"""
        const val CHAT_IDENTIFIER_JSON = """"{\"channel\":\"Chat\"}""""
        const val ONE_SECOND = 1_000L
        const val ONE_MINUTE = 60_000L
    }
}