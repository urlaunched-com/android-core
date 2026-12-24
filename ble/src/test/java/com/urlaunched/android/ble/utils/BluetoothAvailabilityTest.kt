package com.urlaunched.android.ble.utils

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.location.LocationManager
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class BluetoothAvailabilityTest {
    private val context: Context = RuntimeEnvironment.getApplication()

    @Test
    @Config(sdk = [34])
    fun `bluetooth that is switched off and on again changes the availability`() = runTest {
        setBluetooth(true)
        val values = mutableListOf<Boolean>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            context.bluetoothAvailability().toList(values)
        }

        setBluetooth(false)
        setBluetooth(true)

        assertEquals(listOf(true, false, true), values)
    }

    @Test
    @Config(sdk = [34])
    fun `location is not needed on new versions of Android`() = runTest {
        setBluetooth(true)
        setLocation(false)

        assertEquals(true, context.bluetoothAvailability().first())
    }

    @Test
    @Config(sdk = [30])
    fun `location is needed up to Android 11`() = runTest {
        setBluetooth(true)
        setLocation(false)
        val values = mutableListOf<Boolean>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            context.bluetoothAvailability().toList(values)
        }

        setLocation(true)

        assertEquals(listOf(false, true), values)
    }

    private fun setBluetooth(isOn: Boolean) {
        shadowOf(context.getSystemService(BluetoothManager::class.java).adapter).setEnabled(isOn)
        sendBroadcast(BluetoothAdapter.ACTION_STATE_CHANGED)
    }

    private fun setLocation(isOn: Boolean) {
        shadowOf(context.getSystemService(LocationManager::class.java)).setLocationEnabled(isOn)
        sendBroadcast(LocationManager.PROVIDERS_CHANGED_ACTION)
    }

    private fun sendBroadcast(action: String) {
        context.sendBroadcast(Intent(action))
        shadowOf(context.mainLooper).idle()
    }
}