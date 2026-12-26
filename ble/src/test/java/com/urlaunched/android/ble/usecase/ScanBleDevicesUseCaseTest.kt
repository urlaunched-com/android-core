package com.urlaunched.android.ble.usecase

import android.Manifest.permission.ACCESS_COARSE_LOCATION
import android.Manifest.permission.ACCESS_FINE_LOCATION
import android.Manifest.permission.BLUETOOTH_SCAN
import android.bluetooth.BluetoothManager
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.Build
import com.juul.kable.Filter
import com.juul.kable.PlatformAdvertisement
import com.urlaunched.android.ble.models.ScanStatus
import com.urlaunched.android.ble.scanner.BleScanner
import com.urlaunched.android.ble.utils.BleInitializer
import com.urlaunched.android.ble.utils.BlePermissionsUtil
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ScanBleDevicesUseCaseTest {
    private val context = RuntimeEnvironment.getApplication()

    /** Has no devices, and checks the permission as Kable does. */
    private val scanner = object : BleScanner {
        override fun scanDevices(scanFilters: List<Filter>?) = flow<PlatformAdvertisement> {
            val permission = when {
                Build.VERSION.SDK_INT <= Build.VERSION_CODES.P -> ACCESS_COARSE_LOCATION
                Build.VERSION.SDK_INT <= Build.VERSION_CODES.R -> ACCESS_FINE_LOCATION
                else -> BLUETOOTH_SCAN
            }
            check(context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED) {
                "Missing required $permission for scanning"
            }
            awaitCancellation()
        }
    }

    @Before
    fun setUp() {
        BleInitializer().create(context)
        shadowOf(context.getSystemService(BluetoothManager::class.java).adapter).setEnabled(true)
        shadowOf(context.getSystemService(LocationManager::class.java)).setLocationEnabled(true)
    }

    @Test
    fun `wrong UUID is a failed scan`() = runTest {
        shadowOf(context).grantPermissions(BLUETOOTH_SCAN)

        val status = ScanBleDevicesUseCase(scanner)("not a UUID").first { it !is ScanStatus.ScanResults }

        assertTrue("$status", status is ScanStatus.Failed && status.cause is IllegalArgumentException)
    }

    @Test
    fun `scan starts by itself after the permission is granted`() = assertStartsAfterGrant(BLUETOOTH_SCAN)

    @Test
    @Config(sdk = [30])
    fun `scan needs the location permission up to Android 11`() = assertStartsAfterGrant(ACCESS_FINE_LOCATION)

    @Test
    @Config(sdk = [28])
    fun `scan needs the coarse location permission up to Android 9`() = assertStartsAfterGrant(ACCESS_COARSE_LOCATION)

    private fun assertStartsAfterGrant(permission: String) = runTest {
        shadowOf(context).denyPermissions(*BlePermissionsUtil.getBlePermissionsForApi().toTypedArray())
        val statuses = mutableListOf<ScanStatus>()
        backgroundScope.launch { ScanBleDevicesUseCase(scanner)(SERVICE).toList(statuses) }
        advanceTimeBy(5_000)
        assertEquals(listOf<ScanStatus>(ScanStatus.BluetoothDisabled), statuses)

        shadowOf(context).grantPermissions(permission)
        advanceTimeBy(2_000)

        assertEquals(listOf(ScanStatus.BluetoothDisabled, ScanStatus.ScanResults(emptyList())), statuses)
    }

    private companion object {
        const val SERVICE = "0000180d-0000-1000-8000-00805f9b34fb"
    }
}