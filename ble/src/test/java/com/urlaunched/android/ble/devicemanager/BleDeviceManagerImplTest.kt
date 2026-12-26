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
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkAll
import io.mockk.verify
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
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
            peripheralState.value = State.Connected(this@BleDeviceManagerImplTest.connectionScope)
            connectionScope
        }
    }
    private val connectionScope = TestScope()
    private val states = mutableListOf<DeviceState>()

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

    private fun TestScope.connectedManager(): BleDeviceManager {
        mockPeripheral()
        isReachable = true
        val manager = createManager()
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
            if (firstArg<String>() == ADDRESS) peripheral else callOriginal()
        }
    }

    private fun TestScope.createManager(): BleDeviceManager {
        val context: Context = RuntimeEnvironment.getApplication()
        KableInitializer().create(context)
        shadowOf(RuntimeEnvironment.getApplication())
            .grantPermissions(*BlePermissionsUtil.getBlePermissionsForApi().toTypedArray())
        context.getSystemService(BluetoothManager::class.java).adapter?.let { shadowOf(it).setEnabled(true) }

        return BleDeviceManagerImpl(
            loggingEnabled = false,
            coroutineDispatcher = UnconfinedTestDispatcher(testScheduler),
            context = context
        )
    }

    private fun TestScope.collectStates(deviceStates: Flow<DeviceState>) {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { deviceStates.toList(states) }
    }

    private companion object {
        const val ADDRESS = "00:00:00:00:00:01"
        const val WRONG_ADDRESS = "NOT_AN_ADDRESS"
        const val SERVICE = "0000180d-0000-1000-8000-00805f9b34fb"
        const val CHARACTERISTIC = "00002a37-0000-1000-8000-00805f9b34fb"
    }
}