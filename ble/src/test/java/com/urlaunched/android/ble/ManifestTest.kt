package com.urlaunched.android.ble

import android.Manifest.permission.ACCESS_COARSE_LOCATION
import android.Manifest.permission.ACCESS_FINE_LOCATION
import android.Manifest.permission.BLUETOOTH
import android.Manifest.permission.BLUETOOTH_ADMIN
import android.Manifest.permission.BLUETOOTH_CONNECT
import android.Manifest.permission.BLUETOOTH_SCAN
import android.content.Context
import android.content.pm.FeatureInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
class ManifestTest {
    private val context: Context = RuntimeEnvironment.getApplication()
    private val packageInfo: PackageInfo = context.packageManager.getPackageInfo(
        context.packageName,
        PackageManager.GET_PERMISSIONS or PackageManager.GET_CONFIGURATIONS
    )

    @Test
    @Config(sdk = [30])
    fun `an app gets the permissions of old versions of Android`() {
        assertTrue(BLUETOOTH in permissions())
        assertTrue(BLUETOOTH_ADMIN in permissions())
        assertTrue(ACCESS_COARSE_LOCATION in permissions())
        assertTrue(ACCESS_FINE_LOCATION in permissions())
    }

    @Test
    @Config(sdk = [34])
    fun `an app gets the permissions of new versions of Android`() {
        assertTrue(BLUETOOTH_SCAN in permissions())
        assertTrue(BLUETOOTH_CONNECT in permissions())
    }

    @Test
    fun `an app names Bluetooth Low Energy as an optional feature`() {
        val feature = packageInfo.reqFeatures.orEmpty().single { it.name == PackageManager.FEATURE_BLUETOOTH_LE }

        assertEquals(0, feature.flags and FeatureInfo.FLAG_REQUIRED)
    }

    private fun permissions(): List<String> = packageInfo.requestedPermissions.orEmpty().toList()
}