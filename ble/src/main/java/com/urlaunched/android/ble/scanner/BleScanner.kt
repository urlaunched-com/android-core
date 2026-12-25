package com.urlaunched.android.ble.scanner

import com.juul.kable.Filter
import com.juul.kable.PlatformAdvertisement
import kotlinx.coroutines.flow.Flow

interface BleScanner {
    fun scanDevices(scanFilters: List<Filter>? = null): Flow<PlatformAdvertisement>
}