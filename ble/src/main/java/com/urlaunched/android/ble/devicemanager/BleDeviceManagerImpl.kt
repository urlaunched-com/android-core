package com.urlaunched.android.ble.devicemanager

import android.content.Context
import android.content.pm.PackageManager
import com.juul.kable.Peripheral
import com.juul.kable.State
import com.juul.kable.characteristicOf
import com.juul.kable.logs.Logging
import com.urlaunched.android.ble.models.DeviceState
import com.urlaunched.android.ble.models.toDeviceState
import com.urlaunched.android.ble.utils.BlePermissionsUtil
import com.urlaunched.android.ble.utils.bluetoothAvailability
import com.urlaunched.android.ble.utils.isBluetoothSupported
import com.urlaunched.android.ble.utils.toResponse
import com.urlaunched.android.common.response.Response
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.WhileSubscribed
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.dropWhile
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.uuid.Uuid

class BleDeviceManagerImpl(
    private val loggingEnabled: Boolean,
    coroutineDispatcher: CoroutineDispatcher,
    private val context: Context
) : BleDeviceManager {
    private val coroutineScope = CoroutineScope(coroutineDispatcher + SupervisorJob())
    private var childCoroutineScope = coroutineScope.childScope()

    private val currentPeripheral = MutableStateFlow<Peripheral?>(null)
    private val connectionFailure = MutableStateFlow<DeviceState.Disconnected?>(null)
    private val currentTarget = MutableStateFlow<Target?>(null)

    private var connectionAttempt = 0

    private val reconnectChannel = Channel<Unit>()

    private val bluetoothAvailability = context.bluetoothAvailability()

    private val permissionsGranted = flow {
        while (true) {
            emit(
                BlePermissionsUtil.getBlePermissionsForApi()
                    .all { permission -> context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED }
            )
            delay(1.seconds)
        }
    }
        .distinctUntilChanged()
        .shareIn(
            scope = coroutineScope,
            started = SharingStarted.WhileSubscribed(replayExpiration = Duration.ZERO),
            replay = 1
        )

    @OptIn(ExperimentalCoroutinesApi::class)
    private val bleConnection = combine(
        currentTarget.filterNotNull(),
        // Use channel here for ability to rebuild connection flow on event to be able to reconnect to a device by user action
        reconnectChannel
            .receiveAsFlow()
            .onStart {
                emit(Unit)
            }
    ) { target, _ -> target }.flatMapLatest { target ->
        // Cancel current connection scopes, if any and create new one to avoid duplicate connections
        childCoroutineScope.cancel()
        childCoroutineScope = coroutineScope.childScope()
        connectionFailure.value = null
        connectionAttempt = 0

        val peripheral = try {
            Peripheral(target.address) {
                logging {
                    level = if (loggingEnabled) Logging.Level.Data else Logging.Level.Events
                }
            }
        } catch (error: Exception) {
            if (error is CancellationException) throw error
            // The scope has nobody else to catch it. The flow goes on, so the next address or reconnect() can work
            val isBluetoothSupported = context.isBluetoothSupported()
            val deviceState =
                if (isBluetoothSupported) DeviceState.Disconnected(error.message) else DeviceState.BluetoothUnavailable
            return@flatMapLatest flowOf(ConnectionState(target, peripheral = null, deviceState))
        }

        val connectionScope = childCoroutineScope
        // The peripheral has a scope of its own, without this the device stays connected
        connectionScope.coroutineContext.job.invokeOnCompletion { peripheral.close() }
        currentPeripheral.value = peripheral
        enableAutoReconnect(connectionScope, peripheral)

        combine(
            peripheral.state,
            bluetoothAvailability,
            permissionsGranted,
            connectionFailure
        ) { state, isBluetoothAvailable, permissionsGranted, connectionFailure ->
            val deviceState = state.toDeviceState(connectionAttempt)

            when {
                !isBluetoothAvailable || !permissionsGranted -> DeviceState.BluetoothUnavailable

                deviceState is DeviceState.Connected -> deviceState

                // Every attempt goes from Disconnected to Connecting and back, only one of the two is shown
                else -> connectionFailure ?: DeviceState.Connecting(connectionAttempt)
            }
        }
            .distinctUntilChanged()
            .onCompletion {
                currentPeripheral.value = null
                childCoroutineScope.cancel()
            }
            .map { deviceState -> ConnectionState(target, peripheral, deviceState) }
    }.shareIn(
        scope = coroutineScope,
        started = SharingStarted.WhileSubscribed(
            stopTimeout = connectionKeepAliveTime,
            // The last state of a closed connection says nothing about the next one
            replayExpiration = Duration.ZERO
        ),
        replay = 1
    )

    override fun connectToDevice(address: String): Flow<DeviceState> {
        val target = checkNotNull(
            currentTarget.updateAndGet { current ->
                if (current?.address == address) current else Target(address, number = (current?.number ?: 0) + 1)
            }
        )

        // Skips only what was before this device. The states of a device after it come too, whoever connects to that one
        return bleConnection
            .dropWhile { connection -> connection.target.number < target.number }
            .map { connection -> connection.deviceState }
    }

    override suspend fun reconnect() {
        childCoroutineScope.cancel()
        currentPeripheral.value = null
        reconnectChannel.send(Unit)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun observeCharacteristic(
        service: String,
        characteristic: String,
        onSubscription: suspend () -> Unit
    ): Flow<ByteArray> = // Resubscribe on every reconnection
        bleConnection.filter { connection ->
            connection.deviceState is DeviceState.Connected && connection.target == currentTarget.value
        }.flatMapLatest { connection ->
            currentPeripheral.filterNotNull().flatMapLatest { peripheral ->
                // The peripheral after this one is not connected yet, its own state comes later
                if (peripheral !== connection.peripheral) return@flatMapLatest emptyFlow()

                peripheral
                    .observe(
                        characteristicOf(
                            service = Uuid.parse(service),
                            characteristic = Uuid.parse(characteristic)
                        )
                    )
                    .onStart {
                        onSubscription()
                    }
            }
        }

    override suspend fun readCharacteristic(service: String, characteristic: String): Response<ByteArray> =
        runCatching {
            awaitConnectedPeripheral().read(
                characteristicOf(service = Uuid.parse(service), characteristic = Uuid.parse(characteristic))
            )
        }.toResponse()

    override suspend fun writeData(service: String, characteristic: String, data: ByteArray): Response<Unit> =
        runCatching {
            awaitConnectedPeripheral().write(
                characteristic = characteristicOf(service = Uuid.parse(service), characteristic = Uuid.parse(characteristic)),
                data = data
            )
        }.toResponse()

    // Connects or reconnects to BLE device if no connection is established and bluetooth is on
    // Repeats a failed attempt after a delay, several failed ones in a row are a disconnection for the app
    private fun enableAutoReconnect(scope: CoroutineScope, peripheral: Peripheral) {
        scope.launch {
            combine(bluetoothAvailability, peripheral.state, permissionsGranted, BleDeviceManagerImpl::AutoConnectInfo)
                .filter { (isBluetoothAvailable, connectionState, permissionsGranted) ->
                    isBluetoothAvailable && connectionState is State.Disconnected && permissionsGranted
                }.collect {
                    // Ble connection status transitions from Disconnected to Connecting and again to Disconnected on connect failure,
                    // so this collectLatest block will be triggered again
                    // when bluetooth is ready for another connection attempt without need for loops
                    scope.ensureActive()
                    connectionAttempt++

                    delay(reconnectDelay)

                    try {
                        peripheral.connect()
                        connectionAttempt = 0
                        connectionFailure.value = null
                    } catch (error: Exception) {
                        if (error is CancellationException) {
                            throw error // Rethrow cancellation exception to honour coroutines cancellation guaranties
                        }
                        if (connectionAttempt >= ATTEMPTS_BEFORE_DISCONNECTED) {
                            connectionFailure.value = DeviceState.Disconnected(error.message)
                        }
                    }
                }
        }
    }

    private fun CoroutineScope.childScope() = CoroutineScope(coroutineContext + Job(coroutineContext[Job]))

    // The peripheral can be closed and replaced by another one meanwhile
    @OptIn(ExperimentalCoroutinesApi::class)
    private suspend fun awaitConnectedPeripheral(): Peripheral = currentPeripheral
        .filterNotNull()
        .flatMapLatest { peripheral -> peripheral.state.filter { it is State.Connected }.map { peripheral } }
        .first()

    /** [number] grows with every change of the device, so the states before and after it can be told apart. */
    private data class Target(val address: String, val number: Int)

    private class ConnectionState(val target: Target, val peripheral: Peripheral?, val deviceState: DeviceState)

    private data class AutoConnectInfo(
        val isBluetoothAvailable: Boolean,
        val peripheralState: State,
        val permissionsGranted: Boolean
    )

    companion object {
        private const val ATTEMPTS_BEFORE_DISCONNECTED = 3
        private val reconnectDelay = 1.seconds
        private val connectionKeepAliveTime = 5.seconds
    }
}