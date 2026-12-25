package com.urlaunched.android.network.sockets

import com.urlaunched.android.common.socket.ActionCableSocketEventMessage
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.onSubscription
import kotlinx.coroutines.isActive
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.plus
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.OkHttpClient

class ActionCableSocket internal constructor(
    private val getSocketUrl: suspend () -> String,
    private val okHttpClient: OkHttpClient,
    coroutineDispatcher: CoroutineDispatcher,
    private val getHeaders: suspend () -> Map<String, String> = { emptyMap() },
    private val keepConnectionMillis: Long = 0
) {
    private val coroutineScope = CoroutineScope(coroutineDispatcher + SupervisorJob())

    // Subscribers use their own threads, so these fields are read and changed only under the lock
    private val lock = Any()
    private var currentSession: ActionCableSession? = null
    private var subscribersCount = 0
    private var closingJob: Job? = null

    /**
     * Subscribes to the channel while the flow is collected. All subscribers share one connection, which is opened for
     * the first and closed after the last of them.
     *
     * After [ActionCableSocketEventMessage.Error] the socket goes on to connect on its own, don't subscribe again.
     *
     * When the user changes, stop all collectors of the previous one before a new one starts, for example with
     * `flatMapLatest` or `cancelAndJoin`. Otherwise the new one joins the connection of the previous user.
     */
    fun subscribeToChannel(
        channelName: String,
        params: Map<String, JsonElement> = mapOf()
    ): Flow<ActionCableSocketEventMessage<JsonElement>> {
        // We use map here because Action Cable expects identifier element to be a json string with channel name and variable parameters
        val identifier =
            JsonObject((mapOf(IDENTIFIER_CHANNEL_NAME_KEY to JsonPrimitive(channelName)) + params).toSortedMap()).toString()

        return flow {
            val session = joinSession()
            var isSubscribed = false

            try {
                emitAll(
                    session.events
                        .onSubscription {
                            val isChannelOpened = session.addSubscription(identifier)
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
                    session.removeSubscription(identifier)
                }
                leaveSession()
            }
        }
    }

    /** Closes the connection for good. The subscribers get no more events, the socket can't be used again. */
    fun close() {
        coroutineScope.cancel()
    }

    private fun joinSession(): ActionCableSession = synchronized(lock) {
        closingJob?.cancel()
        subscribersCount++

        currentSession ?: ActionCableSession(
            getSocketUrl = getSocketUrl,
            getHeaders = getHeaders,
            okHttpClient = okHttpClient,
            coroutineScope = coroutineScope + SupervisorJob(coroutineScope.coroutineContext.job)
        ).also { currentSession = it }
    }

    private fun leaveSession() = synchronized(lock) {
        subscribersCount--

        if (subscribersCount == 0) {
            if (keepConnectionMillis > 0) {
                closingJob = coroutineScope.launch {
                    delay(keepConnectionMillis)
                    synchronized(lock) { if (isActive) closeSession() }
                }
            } else {
                closeSession()
            }
        }
    }

    private fun closeSession() {
        currentSession?.close()
        currentSession = null
    }

    companion object {
        private const val IDENTIFIER_CHANNEL_NAME_KEY = "channel"
    }
}