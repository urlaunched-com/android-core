package com.urlaunched.android.ble.utils

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.location.LocationManager
import android.os.Build
import androidx.core.location.LocationManagerCompat
import androidx.startup.Initializer
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged

internal lateinit var bleContext: Context
    private set

/** Gives the context to the use cases, which don't take one. */
internal class BleInitializer : Initializer<Unit> {
    override fun create(context: Context) {
        bleContext = context.applicationContext
    }

    override fun dependencies(): List<Class<out Initializer<*>>> = emptyList()
}

/** Tells whether devices can be found: Bluetooth is on, and up to Android 11 the location is on too. */
internal fun Context.bluetoothAvailability(): Flow<Boolean> = callbackFlow {
    val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            trySend(isBluetoothAvailable())
        }
    }
    val filter = IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED).apply {
        addAction(LocationManager.PROVIDERS_CHANGED_ACTION)
    }

    registerReceiver(receiver, filter)
    trySend(isBluetoothAvailable())

    awaitClose { unregisterReceiver(receiver) }
}
    .conflate()
    .distinctUntilChanged()

internal fun Context.isBluetoothSupported(): Boolean = bluetoothAdapter != null

private val Context.bluetoothAdapter: BluetoothAdapter?
    get() = getSystemService(BluetoothManager::class.java)?.adapter

private fun Context.isBluetoothAvailable(): Boolean {
    val isBluetoothOn = bluetoothAdapter?.isEnabled == true
    val isLocationOn = Build.VERSION.SDK_INT > Build.VERSION_CODES.R || isLocationEnabled()

    return isBluetoothOn && isLocationOn
}

private fun Context.isLocationEnabled(): Boolean =
    getSystemService(LocationManager::class.java)?.let(LocationManagerCompat::isLocationEnabled) == true