package com.urlaunched.android.design.ui.imagepicker

/**
 * Why [rememberImagePicker] gives no image. The text of the message is up to the app. A `when` needs an `else`, there can
 * be more cases later.
 */
sealed interface ImagePickerError {
    /** The user refused the camera permission now or before. If it was for good, only the app settings can grant it. */
    data object CameraPermissionDenied : ImagePickerError

    /** The device has no camera app or no gallery. */
    data object AppNotFound : ImagePickerError

    /** An image could not be read, or there was no space for its copy. */
    data object FileAccessFailed : ImagePickerError

    data class TooLarge(val maxFileSizeBytes: Long) : ImagePickerError

    /** An image is damaged, is no image, or does not fit into the target size of [ImageCompression]. */
    data object CompressionFailed : ImagePickerError
}