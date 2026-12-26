package com.urlaunched.android.ble.devicemanager

import android.bluetooth.BluetoothManager
import android.content.Context
import com.juul.kable.Characteristic
import com.juul.kable.KableInitializer
import com.juul.kable.Peripheral
import com.juul.kable.State
import com.urlaunched.android.ble.models.DeviceState
import com.urlaunched.android.ble.utils.BlePermissionsUtil
import com.urlaunched.android.common.response.ErrorData
import com.urlaunched.android.common.response.Response
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkAll
import io.mockk.verify
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowBluetoothAdapter
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BleDeviceManagerImplTest {
    private val peripheralState = MutableStateFlow<State>(State.Disconnected())
    private val observation = FakeObservation(peripheralState, value = 1)
    private var isReachable = false
    private val peripheral = mockk<Peripheral>(relaxed = true) {
        every { state } returns peripheralState
        coEvery { connect() } coAnswers {
            peripheralState.value = State.Connecting.Bluetooth
            delay(100)
            if (!isReachable) {
                peripheralState.value = State.Disconnected()
                throw IOException("No answer")
            }
            peripheralState.value = State.Connecting.Observes
            observation.onConnected()
            peripheralState.value = State.Connected(this@BleDeviceManagerImplTest.connectionScope)
            connectionScope
        }
        every { close() } answers { peripheralState.value = State.Disconnected() }
        every { observe(any(), any()) } answers { observation.observe(secondArg()) }
    }

    // Is connected only when the test changes its state
    private val nextPeripheralState = MutableStateFlow<State>(State.Disconnected())
    private val nextObservation = FakeObservation(nextPeripheralState, value = 2)
    private val nextPeripheral = mockk<Peripheral>(relaxed = true) {
        every { state } returns nextPeripheralState
        coEvery { connect() } coAnswers { awaitCancellation() }
        coEvery { read(any<Characteristic>()) } returns NEXT_VALUE
        every { observe(any(), any()) } answers { nextObservation.observe(secondArg()) }
    }
    private val peripherals = mutableMapOf(ADDRESS to peripheral, NEXT_ADDRESS to nextPeripheral)
    private val connectionScope = TestScope()
    private val states = mutableListOf<DeviceState>()
    private val observed = mutableListOf<Byte>()
    private var observationError: Throwable? = null

    @After
    fun tearDown() = unmockkAll()

    @Test
    fun `device that does not answer is disconnected until it answers`() = runTest {
        connect()

        advanceTimeBy(20_000)
        assertEquals(DeviceState.Disconnected("No answer"), states.last())
        assertEquals(1, states.count { it is DeviceState.Disconnected })

        isReachable = true
        advanceTimeBy(5_000)
        assertEquals(DeviceState.Connected, states.last())
    }

    @Test
    fun `short loss of the connection is not a disconnection`() = runTest {
        isReachable = true
        connect()
        advanceTimeBy(5_000)

        isReachable = false
        peripheralState.value = State.Disconnected()
        advanceTimeBy(1_500)
        isReachable = true
        advanceTimeBy(5_000)

        assertEquals(DeviceState.Connected, states.last())
        assertEquals(2, states.count { it == DeviceState.Connected })
        assertEquals(emptyList<DeviceState>(), states.filterIsInstance<DeviceState.Disconnected>())
    }

    @Test
    fun `attempts are counted anew after a connection`() = runTest {
        connect()
        advanceTimeBy(20_000)
        isReachable = true
        advanceTimeBy(5_000)
        assertEquals(DeviceState.Connected, states.last())
        states.clear()

        isReachable = false
        peripheralState.value = State.Disconnected()
        advanceTimeBy(1_500)
        isReachable = true
        advanceTimeBy(5_000)

        assertEquals(DeviceState.Connected, states.last())
        assertEquals(emptyList<DeviceState>(), states.filterIsInstance<DeviceState.Disconnected>())
    }

    @Test
    fun `device without bluetooth has no connection and does not stop the app`() = runTest {
        ShadowBluetoothAdapter.setIsBluetoothSupported(false)
        val manager = createManager()

        collectStates(manager.connectToDevice(ADDRESS))
        advanceTimeBy(5_000)
        assertEquals(listOf(DeviceState.BluetoothUnavailable), states)

        manager.reconnect()
        advanceTimeBy(5_000)
        assertEquals(DeviceState.BluetoothUnavailable, states.last())
    }

    @Test
    fun `wrong address is a disconnection and the next address connects`() = runTest {
        mockPeripheral()
        isReachable = true
        val manager = createManager()

        collectStates(manager.connectToDevice(WRONG_ADDRESS))
        advanceTimeBy(5_000)
        val disconnected = DeviceState.Disconnected("$WRONG_ADDRESS is not a valid Bluetooth address")
        assertEquals(listOf(disconnected), states)

        manager.reconnect()
        advanceTimeBy(5_000)
        assertEquals(listOf(disconnected, disconnected), states)

        manager.connectToDevice(ADDRESS)
        advanceTimeBy(5_000)
        assertEquals(DeviceState.Connected, states.last())
    }

    @Test
    fun `wrong address after a connection does not keep the old device`() = runTest {
        mockPeripheral()
        isReachable = true
        val manager = createManager()
        collectStates(manager.connectToDevice(ADDRESS))
        advanceTimeBy(5_000)
        assertEquals(DeviceState.Connected, states.last())

        manager.connectToDevice(WRONG_ADDRESS)
        advanceTimeBy(5_000)

        assertTrue("${states.last()}", states.last() is DeviceState.Disconnected)
        verify { peripheral.close() }
    }

    @Test
    fun `cancelled read and write that wait for the connection return nothing`() = runTest {
        val manager = createManager()
        val responses = mutableListOf<Response<*>>()

        val job = launch(UnconfinedTestDispatcher(testScheduler)) {
            launch { responses += manager.readCharacteristic(SERVICE, CHARACTERISTIC) }
            launch { responses += manager.writeData(SERVICE, CHARACTERISTIC, byteArrayOf(1)) }
        }
        job.cancelAndJoin()

        assertEquals(emptyList<Response<*>>(), responses)
    }

    @Test
    fun `timeout of a read that waits for the connection is thrown`() = runTest {
        val manager = createManager()
        var response: Response<ByteArray>? = null

        val result = runCatching {
            withTimeout(1_000) { response = manager.readCharacteristic(SERVICE, CHARACTERISTIC) }
        }

        assertTrue("$result", result.exceptionOrNull() is TimeoutCancellationException)
        assertNull(response)
    }

    @Test
    fun `error of the device is an error response`() = runTest {
        coEvery { peripheral.read(any<Characteristic>()) } throws IOException("No answer")
        coEvery { peripheral.write(any<Characteristic>(), any(), any()) } throws IOException("No answer")
        val manager = connectedManager()

        val error = ErrorData(code = null, message = "No answer")
        assertEquals(Response.Error<ByteArray>(error), manager.readCharacteristic(SERVICE, CHARACTERISTIC))
        assertEquals(Response.Error<Unit>(error), manager.writeData(SERVICE, CHARACTERISTIC, byteArrayOf(1)))
    }

    @Test
    fun `read that is interrupted by a reconnect is an error response`() = runTest {
        // Kable throws the cancellation of the closed peripheral, the caller of the read is not cancelled
        val peripheralScope = CoroutineScope(UnconfinedTestDispatcher(testScheduler) + SupervisorJob())
        coEvery { peripheral.read(any<Characteristic>()) } coAnswers {
            peripheralScope.async<ByteArray> { awaitCancellation() }.await()
        }
        every { peripheral.close() } answers { peripheralScope.cancel("closed") }
        val manager = connectedManager()

        val response = async(UnconfinedTestDispatcher(testScheduler)) {
            manager.readCharacteristic(SERVICE, CHARACTERISTIC)
        }
        manager.reconnect()

        assertEquals(Response.Error<ByteArray>(ErrorData(code = null, message = "closed")), response.await())
    }

    @Test
    fun `device that was left long ago does not start with its old state`() = runTest {
        val manager = managerOfLeftDevice(leftMillis = 6_000)
        peripherals[ADDRESS] = nextPeripheral

        collectStates(manager.connectToDevice(ADDRESS))
        advanceTimeBy(3_000)
        assertConnecting(states)

        connectNextPeripheral()
        assertEquals(DeviceState.Connected, states.last())
    }

    @Test
    fun `device does not start with the state of the one that was just left`() = runTest {
        val manager = managerOfLeftDevice(leftMillis = 1_000)

        collectStates(manager.connectToDevice(NEXT_ADDRESS))
        advanceTimeBy(3_000)
        assertConnecting(states)

        connectNextPeripheral()
        assertEquals(DeviceState.Connected, states.last())
    }

    @Test
    fun `device does not start with the state of the one that is still collected`() = runTest {
        val manager = connectedManager(StandardTestDispatcher(testScheduler))
        val nextStates = mutableListOf<DeviceState>()

        collectStates(manager.connectToDevice(NEXT_ADDRESS), nextStates)
        advanceTimeBy(3_000)
        assertConnecting(nextStates)

        connectNextPeripheral()
        assertEquals(DeviceState.Connected, nextStates.last())
    }

    @Test
    fun `flow of the first device goes on with the next one`() = runTest {
        mockPeripheral()
        isReachable = true
        val manager = createManager(StandardTestDispatcher(testScheduler))
        val deviceStates = manager.connectToDevice(ADDRESS)
        collectStates(deviceStates)
        advanceTimeBy(5_000)
        states.clear()

        manager.connectToDevice(NEXT_ADDRESS)
        advanceTimeBy(3_000)
        assertConnecting(states)

        connectNextPeripheral()
        assertEquals(DeviceState.Connected, states.last())
        assertEquals(DeviceState.Connected, withTimeout(1_000) { deviceStates.first() })
    }

    @Test
    fun `short pause keeps the connection and its state`() = runTest {
        val manager = managerOfLeftDevice(leftMillis = 4_000)

        collectStates(manager.connectToDevice(ADDRESS))
        assertEquals(listOf(DeviceState.Connected), states)

        advanceTimeBy(10_000)
        assertEquals(listOf(DeviceState.Connected), states)
        verify(exactly = 1) { Peripheral(ADDRESS, any()) }
        verify(exactly = 0) { peripheral.close() }
    }

    @Test
    fun `permission that was granted during a pause is known at once`() = runTest {
        mockPeripheral()
        val manager = createManager(StandardTestDispatcher(testScheduler))
        val permissions = BlePermissionsUtil.getBlePermissionsForApi().toTypedArray()
        shadowOf(RuntimeEnvironment.getApplication()).denyPermissions(*permissions)
        val collector = collectStates(manager.connectToDevice(ADDRESS))
        advanceTimeBy(5_000)
        assertEquals(listOf(DeviceState.BluetoothUnavailable), states)
        collector.cancel()
        advanceTimeBy(6_000)
        states.clear()

        shadowOf(RuntimeEnvironment.getApplication()).grantPermissions(*permissions)
        collectStates(manager.connectToDevice(ADDRESS))
        advanceTimeBy(3_000)

        assertConnecting(states)
    }

    @Test
    fun `characteristic of a device that was left long ago is observed after the connection`() = runTest {
        val manager = managerOfLeftDevice(leftMillis = 6_000)
        peripherals[ADDRESS] = nextPeripheral

        manager.connectToDevice(ADDRESS)
        assertObservedAfterConnection(manager)
    }

    @Test
    fun `characteristic is not observed because of the device that was just left`() = runTest {
        val manager = managerOfLeftDevice(leftMillis = 1_000)

        manager.connectToDevice(NEXT_ADDRESS)
        assertObservedAfterConnection(manager)
    }

    @Test
    fun `characteristic is observed again after the connection is lost`() = runTest {
        val manager = connectedManager(StandardTestDispatcher(testScheduler))
        collectCharacteristic(manager)
        advanceTimeBy(1_000)
        assertEquals(listOf<Byte>(1), observed)

        peripheralState.value = State.Disconnected()
        advanceTimeBy(5_000)

        assertEquals(DeviceState.Connected, states.last())
        assertEquals(listOf<Byte>(1, 1), observed)
    }

    @Test
    fun `characteristic is observed again after a reconnect`() = runTest {
        val manager = connectedManager(StandardTestDispatcher(testScheduler))
        collectCharacteristic(manager)
        advanceTimeBy(1_000)
        assertEquals(listOf<Byte>(1), observed)

        peripherals[ADDRESS] = nextPeripheral
        manager.reconnect()
        advanceTimeBy(3_000)
        assertEquals(listOf<Byte>(1), observed)

        connectNextPeripheral()
        assertEquals(listOf<Byte>(1, 2), observed)
    }

    @Test
    fun `read and write that wait go on after a reconnect`() = runTest {
        mockPeripheral()
        val manager = createManager(StandardTestDispatcher(testScheduler))
        collectStates(manager.connectToDevice(ADDRESS))
        advanceTimeBy(1_500)
        val responses = readAndWrite(manager)
        advanceTimeBy(100)

        peripherals[ADDRESS] = nextPeripheral
        manager.reconnect()
        advanceTimeBy(3_000)
        assertEquals(emptyList<Response<*>>(), responses)

        connectNextPeripheral()
        assertEquals(listOf(Response.Success(NEXT_VALUE), Response.Success(Unit)), responses)
    }

    @Test
    fun `read and write that wait go on after the device was left`() = runTest {
        mockPeripheral()
        val manager = createManager(StandardTestDispatcher(testScheduler))
        val collector = collectStates(manager.connectToDevice(ADDRESS))
        advanceTimeBy(1_500)
        val responses = readAndWrite(manager)
        advanceTimeBy(100)

        collector.cancel()
        advanceTimeBy(6_000)
        peripherals[ADDRESS] = nextPeripheral
        collectStates(manager.connectToDevice(ADDRESS))
        advanceTimeBy(3_000)
        assertEquals(emptyList<Response<*>>(), responses)

        connectNextPeripheral()
        assertEquals(listOf(Response.Success(NEXT_VALUE), Response.Success(Unit)), responses)
    }

    @Test
    fun `device is subscribed once for each connection`() = runTest {
        val manager = connectedManager(StandardTestDispatcher(testScheduler))
        var subscriptions = 0
        collectCharacteristic(manager) { subscriptions++ }
        advanceTimeBy(1_000)
        assertEquals(listOf(true), observation.descriptorWrites)

        peripheralState.value = State.Disconnected()
        advanceTimeBy(5_000)

        assertEquals(DeviceState.Connected, states.last())
        assertEquals(listOf(true, true), observation.descriptorWrites)
        assertEquals(2, subscriptions)
    }

    @Test
    fun `answer to a command from onSubscription is observed`() = runTest {
        coEvery { peripheral.write(any<Characteristic>(), any(), any()) } coAnswers { observation.send(ANSWER) }
        coEvery { peripheral.read(any<Characteristic>()) } returns NEXT_VALUE
        val manager = connectedManager(StandardTestDispatcher(testScheduler))
        val responses = mutableListOf<Response<*>>()

        collectCharacteristic(manager) {
            responses += manager.writeData(SERVICE, CHARACTERISTIC, byteArrayOf(1))
            responses += manager.readCharacteristic(SERVICE, CHARACTERISTIC)
        }
        advanceTimeBy(1_000)

        assertEquals(listOf(Response.Success(Unit), Response.Success(NEXT_VALUE)), responses)
        assertEquals(listOf(1, ANSWER), observed)
    }

    @Test
    fun `connection that is lost during the subscription does not end the observation`() = runTest {
        val manager = connectedManager(StandardTestDispatcher(testScheduler))
        observation.onSwitchedOn = {
            observation.onSwitchedOn = {}
            // The error of Android comes before the state
            backgroundScope.launch {
                delay(500)
                peripheralState.value = State.Disconnected()
            }
            throw IOException("GATT_ERROR")
        }
        var subscriptions = 0

        collectCharacteristic(manager) { subscriptions++ }
        advanceTimeBy(10_000)

        assertNull(observationError)
        assertEquals(DeviceState.Connected, states.last())
        assertEquals(listOf<Byte>(1), observed)
        assertEquals(1, subscriptions)
    }

    @Test
    fun `last value of a lost connection is observed`() = runTest {
        val manager = connectedManager(StandardTestDispatcher(testScheduler))
        collectCharacteristic(manager)
        advanceTimeBy(1_000)

        // On several threads the state can overtake a value that came before it
        peripheralState.value = State.Disconnected()
        advanceTimeBy(50)
        observation.send(ANSWER)
        advanceTimeBy(500)

        assertEquals(listOf(1, ANSWER), observed)
    }

    @Test
    fun `subscription that a connected device refuses ends the observation`() = runTest {
        val manager = connectedManager(StandardTestDispatcher(testScheduler))
        observation.onSwitchedOn = { throw IOException("Refused") }

        val collector = collectCharacteristic(manager)
        advanceTimeBy(3_000)

        assertEquals("Refused", observationError?.message)
        assertTrue(collector.isCompleted)
    }

    @Test
    fun `wrong UUID ends the observation at once`() = runTest {
        val manager = connectedManager(StandardTestDispatcher(testScheduler))

        val result = async { runCatching { manager.observeCharacteristic("not a UUID", CHARACTERISTIC).first() } }
        advanceTimeBy(1)

        assertTrue("$result", result.isCompleted && result.await().exceptionOrNull() is IllegalArgumentException)
    }

    @Test
    fun `reconnect that nobody collects returns at once and is not kept for later`() = runTest {
        mockPeripheral()
        isReachable = true
        val manager = createManager(StandardTestDispatcher(testScheduler))
        val deviceStates = manager.connectToDevice(ADDRESS)

        val reconnect = backgroundScope.launch { manager.reconnect() }
        advanceTimeBy(1)
        assertTrue(reconnect.isCompleted)

        collectStates(deviceStates)
        advanceTimeBy(5_000)
        assertEquals(DeviceState.Connected, states.last())
        verify(exactly = 1) { Peripheral(ADDRESS, any()) }
    }

    @Test
    fun `two reconnects in a row give one connection`() = runTest {
        val manager = connectedManager(StandardTestDispatcher(testScheduler))
        states.clear()

        manager.reconnect()
        manager.reconnect()
        advanceTimeBy(5_000)

        assertEquals(DeviceState.Connected, states.last())
        assertEquals(1, states.count { it == DeviceState.Connected })
        coVerify(exactly = 2) { peripheral.connect() }
    }

    @Test
    fun `attempt does not go back to 0 before the connection`() = runTest {
        mockPeripheral()
        coEvery { peripheral.connect() } coAnswers {
            peripheralState.value = State.Connecting.Observes
            // The device is connected before that state is shown
            yield()
            peripheralState.value = State.Connected(this@BleDeviceManagerImplTest.connectionScope)
            connectionScope
        }

        collectStates(createManager(StandardTestDispatcher(testScheduler)).connectToDevice(ADDRESS))
        advanceTimeBy(5_000)

        assertEquals(listOf(DeviceState.Connecting(1), DeviceState.Connected), states)
    }

    private fun TestScope.assertObservedAfterConnection(manager: BleDeviceManager) {
        collectCharacteristic(manager)
        advanceTimeBy(3_000)
        assertEquals(emptyList<Byte>(), observed)

        connectNextPeripheral()
        assertEquals(listOf<Byte>(2), observed)
    }

    private fun assertConnecting(states: List<DeviceState>) {
        assertTrue("$states", states.isNotEmpty() && states.all { it is DeviceState.Connecting })
    }

    private fun TestScope.connectNextPeripheral() {
        nextPeripheralState.value = State.Connected(connectionScope)
        advanceTimeBy(1_000)
    }

    /** The device was connected, then its only collector has left. */
    private fun TestScope.managerOfLeftDevice(leftMillis: Long): BleDeviceManager {
        mockPeripheral()
        isReachable = true
        val manager = createManager(StandardTestDispatcher(testScheduler))
        val collector = collectStates(manager.connectToDevice(ADDRESS))
        advanceTimeBy(5_000)
        assertEquals(DeviceState.Connected, states.last())
        collector.cancel()
        advanceTimeBy(leftMillis)
        states.clear()
        return manager
    }

    private fun TestScope.connectedManager(
        dispatcher: CoroutineDispatcher = UnconfinedTestDispatcher(testScheduler)
    ): BleDeviceManager {
        mockPeripheral()
        isReachable = true
        val manager = createManager(dispatcher)
        collectStates(manager.connectToDevice(ADDRESS))
        advanceTimeBy(5_000)
        assertEquals(DeviceState.Connected, states.last())
        return manager
    }

    private fun TestScope.connect() {
        mockPeripheral()
        collectStates(createManager().connectToDevice(ADDRESS))
    }

    private fun mockPeripheral() {
        mockkStatic("com.juul.kable.PeripheralKt")
        every { Peripheral(any<String>(), any()) } answers {
            peripherals[firstArg<String>()] ?: callOriginal()
        }
    }

    private fun TestScope.createManager(
        dispatcher: CoroutineDispatcher = UnconfinedTestDispatcher(testScheduler)
    ): BleDeviceManager {
        val context: Context = RuntimeEnvironment.getApplication()
        KableInitializer().create(context)
        shadowOf(RuntimeEnvironment.getApplication())
            .grantPermissions(*BlePermissionsUtil.getBlePermissionsForApi().toTypedArray())
        context.getSystemService(BluetoothManager::class.java).adapter?.let { shadowOf(it).setEnabled(true) }

        return BleDeviceManagerImpl(
            loggingEnabled = false,
            coroutineDispatcher = dispatcher,
            context = context
        )
    }

    private fun TestScope.collectStates(
        deviceStates: Flow<DeviceState>,
        destination: MutableList<DeviceState> = states
    ): Job = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { deviceStates.toList(destination) }

    private fun TestScope.collectCharacteristic(
        manager: BleDeviceManager,
        onSubscription: suspend () -> Unit = {}
    ): Job = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
        manager
            .observeCharacteristic(SERVICE, CHARACTERISTIC, onSubscription)
            .catch { error -> observationError = error }
            .collect { observed += it.single() }
    }

    /** Asks for a read and a write at once, the list gets their responses. */
    private fun TestScope.readAndWrite(manager: BleDeviceManager): List<Response<*>> {
        val responses = mutableListOf<Response<*>>()
        backgroundScope.launch { responses += manager.readCharacteristic(SERVICE, CHARACTERISTIC) }
        backgroundScope.launch { responses += manager.writeData(SERVICE, CHARACTERISTIC, byteArrayOf(1)) }
        return responses
    }

    private companion object {
        const val ADDRESS = "00:00:00:00:00:01"
        const val NEXT_ADDRESS = "00:00:00:00:00:02"
        const val WRONG_ADDRESS = "NOT_AN_ADDRESS"
        const val SERVICE = "0000180d-0000-1000-8000-00805f9b34fb"
        const val CHARACTERISTIC = "00002a37-0000-1000-8000-00805f9b34fb"
        const val ANSWER: Byte = 9
        val NEXT_VALUE = byteArrayOf(2)
    }
}