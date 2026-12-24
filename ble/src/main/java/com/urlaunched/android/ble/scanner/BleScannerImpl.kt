package com.urlaunched.android.ble.scanner

import com.juul.kable.Filter
import com.juul.kable.FilterPredicateBuilder
import com.juul.kable.PlatformAdvertisement
import com.juul.kable.Scanner
import com.juul.kable.logs.Logging
import kotlinx.coroutines.flow.Flow

class BleScannerImpl(private val loggingEnabled: Boolean) : BleScanner {
    override fun scanDevices(scanFilters: List<Filter>?): Flow<PlatformAdvertisement> = Scanner {
        logging {
            level = if (loggingEnabled) Logging.Level.Data else Logging.Level.Warnings
        }
        filters {
            // A device is found when it matches one of the filters
            scanFilters?.forEach { filter -> match { add(filter) } }
        }
    }.advertisements

    private fun FilterPredicateBuilder.add(filter: Filter) {
        when (filter) {
            is Filter.Service -> services = listOf(filter.uuid)
            is Filter.Name -> name = filter
            is Filter.Address -> address = filter.address
            is Filter.ManufacturerData -> manufacturerData = listOf(filter)
            is Filter.ServiceData -> serviceData = listOf(filter)
        }
    }
}