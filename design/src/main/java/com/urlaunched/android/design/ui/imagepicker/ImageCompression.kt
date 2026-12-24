package com.urlaunched.android.design.ui.imagepicker

/**
 * How [rememberImagePicker] makes images smaller. The result is a JPEG of at most [targetSizeBytes]. An image that has
 * fewer than [minWidth] * [minHeight] pixels before it gets there is an [ImagePickerError.CompressionFailed].
 */
data class ImageCompression(
    val targetSizeBytes: Long = 5_000_000,
    val minWidth: Int = 1920,
    val minHeight: Int = 1080
)