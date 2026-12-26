package com.urlaunched.android.ble.devicemanager

import com.urlaunched.android.ble.models.DeviceState
import com.urlaunched.android.common.response.Response
import kotlinx.coroutines.flow.Flow

interface BleDeviceManager {
    /**
     * Connects to the device and connects again when the connection is lost, until nobody collects the flow. After
     * several failed attempts in a row the state is [DeviceState.Disconnected] until the device answers, the attempts
     * go on. [reconnect] starts over at once.
     *
     * Without a Bluetooth adapter the state is [DeviceState.BluetoothUnavailable], with an [address] that is not valid
     * [DeviceState.Disconnected] with the reason. Then nothing is tried until [reconnect] or another address.
     */
    fun connectToDevice(address: String): Flow<DeviceState>

    /** Closes the connection and starts over at once. Without a collector there is no connection, so nothing happens. */
    suspend fun reconnect()

    /**
     * The values that the device sends when the characteristic changes.
     *
     * The device is subscribed as soon as it is connected, and again after each lost connection, the flow goes on then.
     * [onSubscription] runs each time after that and before the first value. It can use [writeData] and
     * [readCharacteristic], for example to send a command: its answer comes with the flow. A connection that is lost
     * meanwhile cancels it.
     *
     * The flow ends with an error when the UUID is not valid, or when the subscription or [onSubscription] fails and the
     * device is still connected 2 seconds later, for example because it has no such characteristic or after a timeout in
     * [onSubscription].
     */
    fun observeCharacteristic(
        service: String,
        characteristic: String,
        onSubscription: suspend () -> Unit = {}
    ): Flow<ByteArray>

    /** Waits until the device is connected. If it may never be, limit the time, for example with `withTimeout`. */
    suspend fun readCharacteristic(service: String, characteristic: String): Response<ByteArray>

    /**
     * Waits until the device is connected, as [readCharacteristic] does.
     *
     * Writes without a response of the device, so the characteristic has to allow that (the property "Write Without
     * Response"), otherwise the result is an error. A success does not mean that the device has got the [data].
     */
    suspend fun writeData(service: String, characteristic: String, data: ByteArray): Response<Unit>
}