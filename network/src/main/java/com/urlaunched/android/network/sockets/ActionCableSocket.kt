package com.urlaunched.android.network.sockets

import com.urlaunched.android.common.socket.ActionCableSocketEventMessage
import com.urlaunched.android.network.sockets.models.ActionCableCommandRemoteModel
import com.urlaunched.android.network.sockets.models.ActionCableMessageRemoteModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.SendChannel
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onSubscription
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerializationException
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.modules.SerializersModule
import kotlinx.serialization.modules.polymorphic
import okhttp3.Headers.Companion.toHeaders
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.io.IOException
import java.time.Instant
import java.util.concurrent.atomic.AtomicLong

class ActionCableSocket internal constructor(
    private val getSocketUrl: suspend () -> String,
    private val okHttpClient: OkHttpClient,
    coroutineDispatcher: CoroutineDispatcher,
    private val getHeaders: suspend () -> Map<String, String> = { emptyMap() }
) {
    @OptIn(ExperimentalSerializationApi::class)
    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        explicitNulls = false
        serializersModule = SerializersModule {
            polymorphic(ActionCableMessageRemoteModel::class) {
                defaultDeserializer { ActionCableMessageRemoteModel.Message.serializer() }
            }
        }
    }

    private val coroutineScope = CoroutineScope(coroutineDispatcher + SupervisorJob())

    // Subscribers and OkHttp use their own threads, so both fields are read and changed only under the lock
    private val lock = Any()
    private var connectedWebSocket: WebSocket? = null
    private val activeSubscriptions = mutableListOf<String>()

    private val newSubscriptions = Channel<Unit>(Channel.CONFLATED)

    // It never completes while it has subscribers, because shareIn doesn't start a completed flow for a new one
    private val socketEventsFlow = flow {
        while (true) {
            emitAll(connectWithRetries())
            // The server asked not to reconnect, so the next connection is opened only for a new subscription
            newSubscriptions.receive()
        }
    }.shareIn(coroutineScope, SharingStarted.WhileSubscribed(KEEP_CONNECTION_TIMEOUT))

    fun subscribeToChannel(
        channelName: String,
        params: Map<String, JsonElement> = mapOf()
    ): Flow<ActionCableSocketEventMessage<JsonElement>> {
        // We use map here because Action Cable expects identifier element to be a json string with channel name and variable parameters
        val identifier =
            JsonObject((mapOf(IDENTIFIER_CHANNEL_NAME_KEY to JsonPrimitive(channelName)) + params).toSortedMap()).toString()

        return flow {
            var isSubscribed = false

            try {
                emitAll(
                    socketEventsFlow
                        .onSubscription {
                            val isChannelOpened = addSubscription(identifier)
                            isSubscribed = true
                            // If socket is already connected we wouldn't get ActionCableSocketMessage.Connected() event by normal means,
                            // so we emit it manually if subscription to chanel with given identity doesn't exist
                            if (isChannelOpened) {
                                emit(ActionCableSocketEventMessage.Connected())
                            }
                        }
                        .filter { message ->
                            when (message) {
                                is ActionCableSocketEventMessage.Message -> message.identifier == identifier
                                is ActionCableSocketEventMessage.Subscribed -> message.identifier == identifier
                                is ActionCableSocketEventMessage.SubscriptionRejected -> message.identifier == identifier
                                else -> true
                            }
                        }
                )
            } finally {
                if (isSubscribed) {
                    removeSubscription(identifier)
                }
            }
        }
    }

    /** Closes the connection for good. The subscribers get no more events, the socket can't be used again. */
    fun close() {
        coroutineScope.cancel()
    }

    private fun connectWithRetries(): Flow<ActionCableSocketEventMessage<JsonElement>> = flow {
        var failuresInRow = 0
        var isErrorSent = false

        emitAll(
            connect()
                .onEach { event ->
                    when (event) {
                        is ActionCableSocketEventMessage.Connected -> {
                            failuresInRow = 0
                            isErrorSent = false
                        }

                        // Only the subscriptions after this event are new
                        is ActionCableSocketEventMessage.Disconnected -> newSubscriptions.tryReceive()

                        else -> {}
                    }
                }
                .retryWhen { cause, _ ->
                    failuresInRow++

                    // Subscribers don't know about short connection problems, and get a long one only once
                    val isConnectionProblem = cause is IOException || cause is ActionCableStaleConnectionException
                    if (!isErrorSent && (!isConnectionProblem || failuresInRow > SILENT_RETRY_ATTEMPTS)) {
                        isErrorSent = true
                        emit(ActionCableSocketEventMessage.Error(cause))
                    }

                    delay((INITIAL_RETRY_DELAY * failuresInRow).coerceAtMost(MAX_RETRY_DELAY))
                    true
                }
        )
    }

    // The buffer has no limit, because OkHttp gives the messages in their order on its own thread and they can't be lost
    private fun connect(): Flow<ActionCableSocketEventMessage<JsonElement>> = callbackFlow {
        val lastPingTimeMillis = AtomicLong(NOT_OPENED)
        val request = Request.Builder()
            .url(getSocketUrl())
            .headers(getHeaders().toHeaders())
            .build()

        val webSocket = okHttpClient.newWebSocket(
            request,
            object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) {
                    lastPingTimeMillis.set(Instant.now().toEpochMilli())
                }

                override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                    channel.close(ActionCableStaleConnectionException())
                }

                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                    channel.close(t)
                }

                override fun onMessage(webSocket: WebSocket, text: String) {
                    val message = try {
                        json.decodeFromString<ActionCableMessageRemoteModel>(text)
                    } catch (exception: SerializationException) {
                        trySend(ActionCableSocketEventMessage.Error(exception))
                        return
                    }

                    if (message is ActionCableMessageRemoteModel.Ping) {
                        lastPingTimeMillis.set(Instant.now().toEpochMilli())
                    } else {
                        handleMessage(channel, webSocket, message)
                    }
                }
            }
        )

        launch {
            while (isActive) {
                if (Instant.now().toEpochMilli() - lastPingTimeMillis.get() > SOCKET_STALE_THRESHOLD) {
                    channel.close(ActionCableStaleConnectionException())
                }
                delay(LAST_PING_POLL_DELAY)
            }
        }

        awaitClose {
            setDisconnected()
            webSocket.close(SOCKET_CLOSURE_CODE, null)
        }
    }.buffer(Channel.UNLIMITED)

    private fun handleMessage(
        events: SendChannel<ActionCableSocketEventMessage<JsonElement>>,
        webSocket: WebSocket,
        message: ActionCableMessageRemoteModel
    ) {
        when (message) {
            is ActionCableMessageRemoteModel.Welcome -> synchronized(lock) {
                // It fails if this connection is closed already, then a newer one can be in use
                if (events.trySend(ActionCableSocketEventMessage.Connected()).isSuccess) {
                    connectedWebSocket = webSocket
                    activeSubscriptions.distinct().forEach { identifier ->
                        webSocket.sendCommand(identifier, SUBSCRIBE_TO_CHANNEL_ACTION)
                    }
                }
            }

            is ActionCableMessageRemoteModel.ConfirmSubscription -> {
                events.trySend(ActionCableSocketEventMessage.Subscribed(message.identifier))
            }

            is ActionCableMessageRemoteModel.RejectSubscription -> {
                events.trySend(ActionCableSocketEventMessage.SubscriptionRejected(message.identifier))
            }

            is ActionCableMessageRemoteModel.Message -> {
                events.trySend(
                    ActionCableSocketEventMessage.Message(identifier = message.identifier, body = message.message)
                )
            }

            is ActionCableMessageRemoteModel.Disconnect -> {
                if (message.reconnect == true) {
                    events.close(ActionCableStaleConnectionException())
                } else {
                    setDisconnected()
                    events.trySend(ActionCableSocketEventMessage.Disconnected(message.reason))
                    events.close()
                }
            }

            is ActionCableMessageRemoteModel.Ping -> {}
        }
    }

    /** @return true if the socket is connected and this is the first subscription with the [identifier]. */
    private fun addSubscription(identifier: String): Boolean = synchronized(lock) {
        val webSocket = connectedWebSocket.takeUnless { activeSubscriptions.contains(identifier) }
        activeSubscriptions.add(identifier)
        newSubscriptions.trySend(Unit)
        webSocket?.sendCommand(identifier, SUBSCRIBE_TO_CHANNEL_ACTION)

        webSocket != null
    }

    private fun removeSubscription(identifier: String) = synchronized(lock) {
        // Unsubscribe from channel only if there is no active subscriptions with given identity left to avoid losing subscription
        // in case of several subscriptions with the same identity
        activeSubscriptions.remove(identifier)
        if (!activeSubscriptions.contains(identifier)) {
            connectedWebSocket?.sendCommand(identifier, UNSUBSCRIBE_FROM_CHANNEL_ACTION)
        }
    }

    private fun setDisconnected() = synchronized(lock) {
        connectedWebSocket = null
    }

    private fun WebSocket.sendCommand(identifier: String, command: String) {
        val connectToChannelCommand = json.encodeToString(
            ActionCableCommandRemoteModel(
                identifier = identifier,
                command = command
            )
        )
        send(connectToChannelCommand)
    }

    companion object {
        private const val INITIAL_RETRY_DELAY = 500L
        private const val MAX_RETRY_DELAY = 30_000L
        private const val SILENT_RETRY_ATTEMPTS = 10
        private const val KEEP_CONNECTION_TIMEOUT = 1000L
        private const val SOCKET_STALE_THRESHOLD = 6000L // Default action cable client reconnect behaviour
        private const val SOCKET_CLOSURE_CODE = 1000
        private const val SUBSCRIBE_TO_CHANNEL_ACTION = "subscribe"
        private const val UNSUBSCRIBE_FROM_CHANNEL_ACTION = "unsubscribe"
        private const val IDENTIFIER_CHANNEL_NAME_KEY = "channel"
        private const val LAST_PING_POLL_DELAY = 500L
        private const val NOT_OPENED = Long.MAX_VALUE
    }
}