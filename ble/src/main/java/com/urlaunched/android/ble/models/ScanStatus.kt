package com.urlaunched.android.ble.models

sealed class ScanStatus {
    data class ScanResults(val advertisements: List<BleAdvertisement>) : ScanStatus()
    data class Failed(val cause: Throwable) : ScanStatus()

    /**
     * Bluetooth is off, or the permission to search is not granted, up to Android 11 also when the location is off. The
     * search starts by itself after that.
     */
    data object BluetoothDisabled : ScanStatus()
}