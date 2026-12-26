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
    suspend fun reconnect()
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