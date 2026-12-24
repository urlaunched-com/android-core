package com.urlaunched.android.design.ui.imagepicker

import androidx.compose.runtime.Stable

/** Opens the gallery and the camera, see [rememberImagePicker]. */
@Stable
interface ImagePicker {
    /** True while picked images are copied and compressed. Calls of the functions below are ignored meanwhile. */
    val isProcessing: Boolean

    fun pickFromGallery()

    /** Opens the camera app, after a question for the camera permission if it is not granted yet. */
    fun takePhoto()
}