package com.urlaunched.android.ble.usecase

import android.Manifest
import com.juul.kable.Filter
import com.juul.kable.PlatformAdvertisement
import com.juul.kable.UnmetRequirementException
import com.urlaunched.android.ble.models.BleAdvertisement
import com.urlaunched.android.ble.models.ScanStatus
import com.urlaunched.android.ble.scanner.BleScanner
import com.urlaunched.android.ble.utils.BlePermissionsUtil
import com.urlaunched.android.ble.utils.bleContext
import com.urlaunched.android.ble.utils.bluetoothAvailability
import com.urlaunched.android.ble.utils.permissionsGranted
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.scan
import kotlin.coroutines.cancellation.CancellationException
import kotlin.uuid.Uuid

class ScanBleDevicesUseCase(private val bleScanner: BleScanner) {
    // An app may ask for the permission to connect later
    private val scanPermissions = BlePermissionsUtil.getBlePermissionsForApi() - Manifest.permission.BLUETOOTH_CONNECT

    @OptIn(ExperimentalCoroutinesApi::class)
    operator fun invoke(uuidFilter: String) = combine(
        bleContext.bluetoothAvailability(),
        bleContext.permissionsGranted(scanPermissions)
    ) { isBluetoothAvailable, permissionsGranted -> isBluetoothAvailable && permissionsGranted }
        .distinctUntilChanged()
        .flatMapLatest { canScan ->
            if (canScan) {
                getScannerFlow(uuidFilter)
            } else {
                flowOf(ScanStatus.BluetoothDisabled)
            }
        }

    private fun getScannerFlow(uuidFilter: String) =
        // A wrong UUID has to fail inside of the flow
        flow { emitAll(bleScanner.scanDevices(scanFilters = listOf(Filter.Service(Uuid.parse(uuidFilter))))) }
            .scan(mapOf<String, PlatformAdvertisement>()) { accumulator, value ->
                accumulator + (value.address to value) // Accumulate and filter out duplicated devices over several scans by their address
            }
            .map<Map<String, PlatformAdvertisement>, ScanStatus> { foundDevices ->
                ScanStatus.ScanResults(
                    foundDevices.values
                        .filter { it.isConnectable == true }
                        .map { device ->
                            BleAdvertisement(
                                name = device.name.orEmpty(),
                                address = device.address
                            )
                        }
                )
            }
            .catch { cause ->
                when (cause) {
                    is CancellationException -> {
                        throw cause // Cancellation exception need to be rethrown for coroutines cancellations guarantees
                    }

                    is UnmetRequirementException -> {
                        emit(ScanStatus.BluetoothDisabled)
                    }

                    is SecurityException -> {
                        emit(ScanStatus.BluetoothDisabled)
                    }

                    else -> {
                        emit(ScanStatus.Failed(cause))
                    }
                }
            }
}