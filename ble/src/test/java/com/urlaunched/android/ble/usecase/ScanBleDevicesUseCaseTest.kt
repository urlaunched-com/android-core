package com.urlaunched.android.ble.usecase

import android.bluetooth.BluetoothManager
import com.juul.kable.Filter
import com.juul.kable.PlatformAdvertisement
import com.urlaunched.android.ble.models.ScanStatus
import com.urlaunched.android.ble.scanner.BleScanner
import com.urlaunched.android.ble.utils.BleInitializer
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ScanBleDevicesUseCaseTest {
    @Test
    fun `wrong UUID is a failed scan`() = runTest {
        val context = RuntimeEnvironment.getApplication()
        BleInitializer().create(context)
        shadowOf(context.getSystemService(BluetoothManager::class.java).adapter).setEnabled(true)
        val scanner = object : BleScanner {
            override fun scanDevices(scanFilters: List<Filter>?) =
                emptyFlow<PlatformAdvertisement>()
        }

        val status = ScanBleDevicesUseCase(scanner)("not a UUID").first { it !is ScanStatus.ScanResults }

        assertTrue("$status", status is ScanStatus.Failed && status.cause is IllegalArgumentException)
    }
}