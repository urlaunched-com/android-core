package com.urlaunched.android.ble.devicemanager

import com.juul.kable.State
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.onSubscription
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * A characteristic of a device with the rules of Kable, see its class `Observation`: it subscribes once for all
 * collectors, tells only the first of them, and subscribes again by itself while it connects.
 *
 * The device sends [value] as soon as it is subscribed.
 */
internal class FakeObservation(private val state: StateFlow<State>, private val value: Byte) {
    /** `true` switches the notifications on. */
    val descriptorWrites = mutableListOf<Boolean>()

    var descriptorMillis = 25L

    /** What the device does when its notifications are switched on. */
    var onSwitchedOn: suspend () -> Unit = {}

    var isSubscribed = false
        private set

    private val values = MutableSharedFlow<ByteArray>(extraBufferCapacity = Int.MAX_VALUE)
    private val subscribers = mutableListOf<suspend () -> Unit>()
    private val mutex = Mutex()
    private var isStarted = false

    fun observe(onSubscription: suspend () -> Unit): Flow<ByteArray> = values
        .onSubscription {
            mutex.withLock {
                subscribers += onSubscription
                if (!isStarted && state.value is State.Connected) {
                    writeDescriptor(true)
                    onSubscription()
                }
            }
        }
        .onCompletion {
            withContext(NonCancellable) {
                mutex.withLock {
                    subscribers -= onSubscription
                    if (isStarted && subscribers.isEmpty() && state.value is State.Connected) writeDescriptor(false)
                }
            }
        }

    /** Kable calls it before the state is `Connected`. */
    suspend fun onConnected() = mutex.withLock {
        isStarted = false
        isSubscribed = false
        if (subscribers.isNotEmpty()) {
            writeDescriptor(true)
            subscribers.forEach { onSubscription -> onSubscription() }
        }
    }

    /** Gets lost as long as the device is not subscribed. */
    suspend fun send(value: Byte) {
        if (isSubscribed) values.emit(byteArrayOf(value))
    }

    private suspend fun writeDescriptor(isOn: Boolean) {
        descriptorWrites += isOn
        delay(descriptorMillis)
        if (isOn) onSwitchedOn()
        isStarted = isOn
        isSubscribed = isOn
        send(value)
    }
}