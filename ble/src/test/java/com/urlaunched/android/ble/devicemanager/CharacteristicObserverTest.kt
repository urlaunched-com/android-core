package com.urlaunched.android.ble.devicemanager

import com.juul.kable.Characteristic
import com.juul.kable.Peripheral
import com.juul.kable.State
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.Runnable
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.coroutines.CoroutineContext
import kotlin.uuid.Uuid

@OptIn(ExperimentalCoroutinesApi::class)
class CharacteristicObserverTest {
    private val peripheralState = MutableStateFlow<State>(State.Connected(TestScope()))
    private val changes = FakeObservation.kableChanges()
    private val observation = FakeObservation(peripheralState, value = 1, changes)
    private val otherObservation = FakeObservation(peripheralState, value = 5, changes)
    private val observer = CharacteristicObserver(
        mockk<Peripheral> {
            every { state } returns peripheralState
            every { observe(any(), any()) } answers {
                val isOther = firstArg<Characteristic>().characteristicUuid == Uuid.parse(OTHER_CHARACTERISTIC)
                (if (isOther) otherObservation else observation).observe(secondArg())
            }
        }
    )
    private val observed = mutableListOf<Byte>()
    private var error: Throwable? = null

    @Test
    fun `every collector is told that the device is subscribed`() = runTest {
        val isSubscribed = mutableListOf<Boolean>()
        backgroundScope.collect { isSubscribed += observation.isSubscribed }
        backgroundScope.collect { isSubscribed += observation.isSubscribed }
        advanceTimeBy(1_000)

        backgroundScope.collect { isSubscribed += observation.isSubscribed }
        advanceTimeBy(1_000)

        assertEquals(listOf(true, true, true), isSubscribed)
        assertEquals(listOf(true), observation.descriptorWrites)
    }

    @Test
    fun `collector that leaves does not end the subscription of the others`() = runTest {
        val first = backgroundScope.collect()
        backgroundScope.collect()
        advanceTimeBy(1_000)
        observed.clear()

        first.cancel()
        advanceTimeBy(1_000)
        observation.send(2)
        advanceTimeBy(1)

        assertEquals(listOf<Byte>(2), observed)
        assertEquals(listOf(true), observation.descriptorWrites)
    }

    @Test
    fun `collector that leaves during the subscription does not end that of the others`() = runTest {
        var subscriptions = 0
        val first = backgroundScope.collect()
        backgroundScope.collect { subscriptions++ }
        advanceTimeBy(1)

        first.cancel()
        advanceTimeBy(1_000)

        assertEquals(1, subscriptions)
        assertEquals(listOf<Byte>(1), observed)
    }

    @Test
    fun `collector that comes when the last one leaves waits for a new subscription`() = runTest {
        var descriptorWrites = emptyList<Boolean>()
        val first = backgroundScope.collect()
        advanceTimeBy(1_000)

        first.cancel()
        backgroundScope.collect { descriptorWrites = observation.descriptorWrites.toList() }
        advanceTimeBy(1_000)

        assertEquals(listOf(true, false, true), descriptorWrites)
        assertEquals(listOf<Byte>(1, 1), observed)
    }

    @Test
    fun `value that comes during onSubscription is observed after it`() = runTest {
        backgroundScope.collect {
            observation.send(2)
            assertEquals(emptyList<Byte>(), observed)
        }
        advanceTimeBy(1_000)

        assertEquals(listOf<Byte>(1, 2), observed)
    }

    @Test
    fun `onSubscription can wait for a value of another characteristic`() = runTest {
        val answers = Channel<Byte>(Channel.UNLIMITED)
        backgroundScope.launch {
            observer.observe(SERVICE, OTHER_CHARACTERISTIC, onSubscription = {}).collect { answers.send(it.single()) }
        }
        advanceTimeBy(1_000)
        assertEquals(5.toByte(), answers.receive())

        var answer: Byte? = null
        backgroundScope.collect { answer = answers.receive() }
        advanceTimeBy(1_000)
        // The values of this one come before the answer and wait until onSubscription ends
        repeat(100) { observation.send(2) }
        otherObservation.send(6)
        advanceTimeBy(1_000)

        assertEquals(6.toByte(), answer)
        assertEquals(listOf<Byte>(1) + List(100) { 2 }, observed)
    }

    @Test
    fun `timeout in onSubscription ends the observation with an error`() = runTest {
        val collector = backgroundScope.collect { withTimeout(500) { awaitCancellation() } }
        advanceTimeBy(5_000)

        assertTrue("$error", error is IllegalStateException && error !is CancellationException)
        // Coroutines can put a copy of the error around it
        assertTrue("$error", generateSequence(error) { it.cause }.any { it is TimeoutCancellationException })
        assertTrue(collector.isCompleted)
    }

    @Test
    fun `timeout in onSubscription of a lost connection does not end the observation`() = runTest {
        var subscriptions = 0
        val collector = backgroundScope.collect { if (++subscriptions == 1) withTimeout(500) { awaitCancellation() } }
        advanceTimeBy(1_000)

        peripheralState.value = State.Disconnected()
        advanceTimeBy(1_000)
        observation.onConnected()
        peripheralState.value = State.Connected(TestScope())
        advanceTimeBy(5_000)

        assertNull(error)
        assertTrue(collector.isActive)
        assertEquals(2, subscriptions)
        assertEquals(listOf<Byte>(1), observed)
    }

    @Test
    fun `cancellation that comes from Kable ends the observation with an error`() = runTest {
        observation.onSwitchedOn = { throw CancellationException("closed") }
        backgroundScope.collect()
        advanceTimeBy(5_000)

        assertTrue("$error", error is IllegalStateException && error !is CancellationException)
        assertEquals("closed", error?.message)
    }

    @Test
    fun `cancelled collector gets no error`() = runTest {
        // One is cancelled in onSubscription, the other one after its timeout
        val waiting = backgroundScope.collect { awaitCancellation() }
        val failed = backgroundScope.collect { withTimeout(500) { awaitCancellation() } }
        advanceTimeBy(1_000)

        waiting.cancel()
        failed.cancel()
        advanceTimeBy(5_000)

        assertNull(error)
        assertTrue(waiting.isCancelled && failed.isCancelled)
        assertEquals(listOf(true, false), observation.descriptorWrites)
    }

    @Test
    fun `collector on a busy thread does not stop the next connection`() = runTest {
        observation.descriptorMillis = 0
        val thread = BusyThread()
        var subscriptions = 0
        CoroutineScope(thread).collect {
            peripheralState.first { it is State.Connected }
            subscriptions++
        }
        thread.runCurrent()
        assertEquals(1, subscriptions)

        // The thread hears of nothing until the device is connected again
        peripheralState.value = State.Disconnected()
        peripheralState.value = State.Connecting.Observes
        val connection = backgroundScope.launch { observation.onConnected() }
        advanceTimeBy(1_000)
        assertTrue(connection.isCompleted)

        peripheralState.value = State.Connected(TestScope())
        thread.runCurrent()
        assertEquals(2, subscriptions)
    }

    private fun CoroutineScope.collect(onSubscription: suspend () -> Unit = {}): Job = launch {
        observer
            .observe(SERVICE, CHARACTERISTIC, onSubscription)
            .catch { error = it }
            .collect { observed += it.single() }
    }

    /** Does its work only when the test says so. */
    private class BusyThread : CoroutineDispatcher() {
        private val work = ArrayDeque<Runnable>()

        override fun dispatch(context: CoroutineContext, block: Runnable) {
            work += block
        }

        fun runCurrent() {
            while (work.isNotEmpty()) work.removeFirst().run()
        }
    }

    private companion object {
        const val SERVICE = "0000180d-0000-1000-8000-00805f9b34fb"
        const val CHARACTERISTIC = "00002a37-0000-1000-8000-00805f9b34fb"
        const val OTHER_CHARACTERISTIC = "00002a38-0000-1000-8000-00805f9b34fb"
    }
}