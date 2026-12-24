package com.urlaunched.android.logger.aspect.samples

import com.urlaunched.android.logger.annotations.NotLoggable

class SampleViewModel {
    fun updateLocation(latitude: Double, longitude: Double) = latitude + longitude

    fun onPasswordChange(password: String) = password.length

    @NotLoggable
    fun notLoggable(value: String) = value
}