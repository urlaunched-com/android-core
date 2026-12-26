package com.urlaunched.android.ble.devicemanager

import com.juul.kable.Characteristic
import com.juul.kable.Peripheral
import com.juul.kable.State
import com.juul.kable.characteristicOf
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.uuid.Uuid

/**
 * Observes the characteristics of [peripheral], each connection anew.
 *
 * What is still observed after a lost connection, Kable subscribes again by itself while it connects. That is too early
 * for `onSubscription`, which can use only a connected device. So an observation ends with its connection.
 */
internal class CharacteristicObserver(private val peripheral: Peripheral) {
    private val subscriptions = ConcurrentHashMap<Characteristic, Subscription>()

    @OptIn(ExperimentalCoroutinesApi::class)
    private val connection: Flow<State.Connected?> = peripheral.state
        .map { state -> state as? State.Connected }
        .distinctUntilChanged()
        .transformLatest { connection ->
            // The last values of a lost connection are still on their way
            if (connection == null) delay(lastValuesTime)
            emit(connection)
        }

    fun observe(service: String, characteristic: String, onSubscription: suspend () -> Unit): Flow<ByteArray> =
        channelFlow {
            connection.collectLatest { connection ->
                if (connection == null) return@collectLatest

                val key = characteristicOf(service = Uuid.parse(service), characteristic = Uuid.parse(characteristic))
                val subscription = subscriptions.getOrPut(key) { Subscription(key) }
                try {
                    subscription.collect(onSubscription, onValue = ::send)
                } catch (error: Exception) {
                    // The error of a lost connection can come before the state, which then cancels this wait
                    delay(connectionLossTime)
                    throw error
                }
            }
        }.buffer(Channel.UNLIMITED)

    /** One for all collectors of [characteristic]. Kable tells only the first of them that the device is subscribed. */
    private inner class Subscription(private val characteristic: Characteristic) {
        private val mutex = Mutex()
        private val isActive = MutableStateFlow(false)
        private var collectors = 0

        suspend fun collect(onSubscription: suspend () -> Unit, onValue: suspend (ByteArray) -> Unit) = coroutineScope {
            val isReady = CompletableDeferred<Unit>()
            val observation = mutex.withLock {
                collectors++
                // Undispatched, so Kable knows this collector before the next one can come or leave
                launch(start = CoroutineStart.UNDISPATCHED) {
                    failWhenCancelledInside {
                        peripheral.observe(characteristic) { isActive.value = true }.collect { value ->
                            // Meanwhile Kable keeps the values, its buffer has no limit and stops no other characteristic
                            isReady.await()
                            onValue(value)
                        }
                    }
                }
            }

            try {
                isActive.first { it }
                failWhenCancelledInside { onSubscription() }
                isReady.complete(Unit)
                observation.join()
            } finally {
                withContext(NonCancellable) {
                    mutex.withLock {
                        observation.cancelAndJoin()
                        if (--collectors == 0) isActive.value = false
                    }
                }
            }
        }
    }

    /** A cancellation that is not the one of this coroutine, as after `withTimeout`, would end it without an error. */
    private suspend fun failWhenCancelledInside(block: suspend () -> Unit) = try {
        block()
    } catch (error: CancellationException) {
        currentCoroutineContext().ensureActive()
        throw IllegalStateException(error.message, error)
    }

    private companion object {
        val lastValuesTime = 100.milliseconds
        val connectionLossTime = 2.seconds
    }
}