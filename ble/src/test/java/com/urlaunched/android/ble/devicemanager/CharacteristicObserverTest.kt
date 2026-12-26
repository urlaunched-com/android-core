package com.urlaunched.android.ble.devicemanager

import com.juul.kable.Peripheral
import com.juul.kable.State
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.Runnable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.coroutines.CoroutineContext

@OptIn(ExperimentalCoroutinesApi::class)
class CharacteristicObserverTest {
    private val peripheralState = MutableStateFlow<State>(State.Connected(TestScope()))
    private val observation = FakeObservation(peripheralState, value = 1)
    private val observer = CharacteristicObserver(
        mockk<Peripheral> {
            every { state } returns peripheralState
            every { observe(any(), any()) } answers { observation.observe(secondArg()) }
        }
    )
    private val observed = mutableListOf<Byte>()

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
        observer.observe(SERVICE, CHARACTERISTIC, onSubscription).collect { observed += it.single() }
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
    }
}