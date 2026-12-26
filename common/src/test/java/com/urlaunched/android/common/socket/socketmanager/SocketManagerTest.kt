package com.urlaunched.android.common.socket.socketmanager

import com.urlaunched.android.common.socket.ActionCableSocketEventMessage
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread

@OptIn(ExperimentalCoroutinesApi::class)
class SocketManagerTest {
    private val events = mutableListOf<ActionCableSocketEventMessage<String>>()
    private val subscriptionTimes = mutableListOf<Long>()

    @Test
    fun `every message is passed to onEvent in order`() = runTest {
        val messages = listOf(
            ActionCableSocketEventMessage.Subscribed(CHANNEL),
            ActionCableSocketEventMessage.Message(CHANNEL, "first"),
            ActionCableSocketEventMessage.Message(CHANNEL, "second")
        )

        createSocketManager().subscribeUpdatesFromRemote(flowOf(*messages.toTypedArray()), events::add)
        runCurrent()

        assertEquals(messages, events)
    }

    @Test
    fun `does not subscribe again when the flow completes`() = runTest {
        createSocketManager().subscribeUpdatesFromRemote(
            socketFlow { emit(ActionCableSocketEventMessage.Message(CHANNEL, "last")) },
            events::add
        )
        advanceTimeBy(ONE_MINUTE)

        assertEquals(1, subscriptionTimes.size)
        assertEquals(1, events.size)
    }

    @Test
    fun `subscribes again after an error and reports it`() = runTest {
        createSocketManager().subscribeUpdatesFromRemote(
            socketFlow { attempt ->
                if (attempt == 1) {
                    emit(ActionCableSocketEventMessage.Error(null))
                } else {
                    emit(ActionCableSocketEventMessage.Message(CHANNEL, "back online"))
                }
                awaitCancellation()
            },
            events::add
        )
        advanceTimeBy(ONE_MINUTE)

        assertEquals(
            listOf(
                ActionCableSocketEventMessage.Error(null),
                ActionCableSocketEventMessage.Message(CHANNEL, "back online")
            ),
            events
        )
    }

    @Test
    fun `waits longer after every error in a row`() = runTest {
        createSocketManager().subscribeUpdatesFromRemote(failingFlow(), events::add)
        advanceTimeBy(3 * ONE_MINUTE)

        assertEquals(listOf(1L, 2L, 4L, 8L, 16L, 30L, 30L, 30L), subscriptionGapsInSeconds().take(8))
        assertEquals(subscriptionTimes.size, events.size)
    }

    @Test
    fun `starts from the shortest delay after a successful subscription`() = runTest {
        createSocketManager().subscribeUpdatesFromRemote(
            socketFlow { attempt ->
                if (attempt == 4) {
                    emit(ActionCableSocketEventMessage.Subscribed(CHANNEL))
                }
                emit(ActionCableSocketEventMessage.Error(null))
            },
            events::add
        )
        advanceTimeBy(ONE_MINUTE)

        assertEquals(listOf(1L, 2L, 4L, 1L, 2L), subscriptionGapsInSeconds().take(5))
    }

    @Test
    fun `subscribes again at once after an error on a long connection`() = runTest {
        createSocketManager().subscribeUpdatesFromRemote(
            socketFlow { attempt ->
                if (attempt == 4) {
                    emit(ActionCableSocketEventMessage.Subscribed(CHANNEL))
                    delay(ONE_MINUTE)
                }
                emit(ActionCableSocketEventMessage.Error(null))
            },
            events::add
        )
        advanceTimeBy(2 * ONE_MINUTE)

        assertEquals(listOf(1L, 2L, 4L, 60L, 2L, 4L), subscriptionGapsInSeconds().take(6))
    }

    @Test
    fun `does not subscribe more often than once a second`() = runTest {
        createSocketManager().subscribeUpdatesFromRemote(
            socketFlow {
                emit(ActionCableSocketEventMessage.Subscribed(CHANNEL))
                delay(300)
                emit(ActionCableSocketEventMessage.Error(null))
            },
            events::add
        )
        advanceTimeBy(ONE_MINUTE)

        assertEquals(List(10) { 1L }, subscriptionGapsInSeconds().take(10))
    }

    @Test
    fun `cancel stops subscribing`() = runTest {
        val socketManager = createSocketManager()
        socketManager.subscribeUpdatesFromRemote(failingFlow(), events::add)
        advanceTimeBy(ONE_MINUTE)
        val subscriptionsBeforeCancel = subscriptionTimes.size

        socketManager.cancel()
        advanceTimeBy(ONE_MINUTE)

        assertEquals(subscriptionsBeforeCancel, subscriptionTimes.size)
    }

    @Test
    fun `new subscription replaces the previous one`() = runTest {
        val socketManager = createSocketManager()
        socketManager.subscribeUpdatesFromRemote(failingFlow(), events::add)
        runCurrent()
        events.clear()

        socketManager.subscribeUpdatesFromRemote(
            flowOf(ActionCableSocketEventMessage.Message(CHANNEL, "new")),
            events::add
        )
        advanceTimeBy(ONE_MINUTE)

        assertEquals(listOf(ActionCableSocketEventMessage.Message(CHANNEL, "new")), events)
    }

    @Test
    fun `cancel from the first event stops the subscription`() = runTest {
        val socketManager = createSocketManager(UnconfinedTestDispatcher(testScheduler))
        var isSubscribed = false

        socketManager.subscribeUpdatesFromRemote(
            socketFlow {
                isSubscribed = true
                try {
                    emit(ActionCableSocketEventMessage.Message(CHANNEL, "first"))
                    awaitCancellation()
                } finally {
                    isSubscribed = false
                }
            },
            onEvent = { socketManager.cancel() }
        )

        assertEquals(1, subscriptionTimes.size)
        assertFalse(isSubscribed)
    }

    @Test
    fun `only the last of parallel subscriptions stays`() {
        val subscriptions = AtomicInteger()
        val scope = CoroutineScope(Dispatchers.Default)
        val socketManager = createSocketManager(scope, Dispatchers.Default)
        val socketFlow = flow<ActionCableSocketEventMessage<String>> {
            subscriptions.incrementAndGet()
            try {
                awaitCancellation()
            } finally {
                subscriptions.decrementAndGet()
            }
        }

        List(8) {
            thread { repeat(500) { socketManager.subscribeUpdatesFromRemote(socketFlow, onEvent = {}) } }
        }.forEach(Thread::join)
        runBlocking {
            withTimeoutOrNull(10_000) {
                // One subscription can also be seen while the replaced ones still end and the last one has not started
                while (scope.coroutineContext.job.children.count() != 1 || subscriptions.get() != 1) delay(10)
            }
        }

        assertEquals(1, subscriptions.get())
        scope.cancel()
    }

    private fun TestScope.createSocketManager(
        coroutineDispatcher: CoroutineDispatcher = StandardTestDispatcher(testScheduler)
    ) = createSocketManager(backgroundScope, coroutineDispatcher)

    private fun createSocketManager(scope: CoroutineScope, coroutineDispatcher: CoroutineDispatcher) =
        SocketManager<String, String>(
            pagingDataFlow = emptyFlow(),
            mapper = { it },
            itemId = { it.hashCode().toLong() },
            itemCreatedAt = { null },
            scope = scope,
            coroutineDispatcher = coroutineDispatcher
        )

    private fun TestScope.failingFlow() = socketFlow { emit(ActionCableSocketEventMessage.Error(null)) }

    private fun TestScope.socketFlow(
        block: suspend FlowCollector<ActionCableSocketEventMessage<String>>.(attempt: Int) -> Unit
    ): Flow<ActionCableSocketEventMessage<String>> = flow {
        subscriptionTimes += currentTime
        // Without a delay between the subscriptions the virtual time never moves
        check(subscriptionTimes.size <= MAX_SUBSCRIPTIONS) { "Subscribes in a loop" }
        block(subscriptionTimes.size)
    }

    private fun subscriptionGapsInSeconds() = subscriptionTimes
        .zipWithNext { previous, next -> next - previous }
        .map { it / 1_000 }

    private companion object {
        const val CHANNEL = "channel"
        const val ONE_MINUTE = 60_000L
        const val MAX_SUBSCRIPTIONS = 1_000
    }
}