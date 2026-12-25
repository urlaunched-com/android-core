package com.urlaunched.android.ble.devicemanager

import android.bluetooth.BluetoothManager
import android.content.Context
import com.juul.kable.Peripheral
import com.juul.kable.State
import com.urlaunched.android.ble.models.DeviceState
import com.urlaunched.android.ble.utils.BlePermissionsUtil
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkAll
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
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

    private fun TestScope.connect() {
        mockkStatic("com.juul.kable.PeripheralKt")
        every { Peripheral(any<String>(), any()) } returns peripheral
        val context: Context = RuntimeEnvironment.getApplication()
        shadowOf(RuntimeEnvironment.getApplication())
            .grantPermissions(*BlePermissionsUtil.getBlePermissionsForApi().toTypedArray())
        shadowOf(context.getSystemService(BluetoothManager::class.java).adapter).setEnabled(true)

        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val manager = BleDeviceManagerImpl(loggingEnabled = false, coroutineDispatcher = dispatcher, context = context)
        backgroundScope.launch(dispatcher) { manager.connectToDevice("00:00:00:00:00:01").toList(states) }
    }
}