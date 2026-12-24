package com.urlaunched.android.design.ui.imagepicker

import androidx.compose.runtime.Stable

/** Opens the gallery and the camera, see [rememberImagePicker]. */
@Stable
interface ImagePicker {
    /**
     * True while picked images are copied and compressed. The functions below do nothing meanwhile, and also while the
     * gallery, the camera or the question for the permission is open.
     */
    val isProcessing: Boolean

    fun pickFromGallery()

    /** Opens the camera app, after a question for the camera permission if it is not granted yet. */
    fun takePhoto()
}