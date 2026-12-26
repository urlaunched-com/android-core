package com.urlaunched.android.design.ui.imagepicker

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.withStarted
import com.urlaunched.android.common.files.FileHelper
import java.io.File
import java.io.IOException

private const val PHOTO_EXTENSION = ".jpg"

/**
 * Picks images from the gallery and takes photos. It draws nothing: the choice between the two and the messages are up
 * to the app.
 *
 * The app needs in its manifest the permission `android.permission.CAMERA` and a `FileProvider` with the authority
 * [fileProviderAuthority], whose paths have `<cache-path name="image_pick" path="image_pick/" />`.
 *
 * The permission makes Google Play hide the app from devices without a camera, unless the manifest also has
 * `<uses-feature android:name="android.hardware.camera" android:required="false" />`.
 *
 * Call it in the screen and not in the dialog that closes when the user chooses the gallery or the camera: a picker that
 * is not on the screen anymore gets no images.
 *
 * A picked image is not lost if Android ends the app while the gallery or the camera is open, or if the screen is
 * recreated.
 *
 * ```
 * val imagePicker = rememberImagePicker(
 *     fileProviderAuthority = "${context.packageName}.provider",
 *     onImagesPicked = viewModel::uploadImages,
 *     onError = viewModel::showImageError
 * )
 * Button(onClick = imagePicker::takePhoto, enabled = !imagePicker.isProcessing) { ... }
 * ```
 *
 * @param onImagesPicked gets the images as files in the cache of the app, which deletes them when it is done. Not
 * called if the user picks nothing. Images that are ready while the app is in the background come when it is back.
 * @param onError called once for each kind of error. The images without an error still come to [onImagesPicked].
 * @param maxImages how many images the user can pick in the gallery at once, at least one. The system has a limit of its
 * own, `MediaStore.getPickImagesMaxLimit()`, more can not be picked. Without the photo picker of the system the user
 * can select more, and only the first [maxImages] come.
 * @param maxFileSizeBytes a larger file is refused before the compression
 * @param compression null leaves the images as they are
 */
@Composable
fun rememberImagePicker(
    fileProviderAuthority: String,
    onImagesPicked: (images: List<File>) -> Unit,
    onError: (error: ImagePickerError) -> Unit,
    maxImages: Int = 1,
    maxFileSizeBytes: Long = Long.MAX_VALUE,
    compression: ImageCompression? = ImageCompression()
): ImagePicker {
    require(maxImages > 0) { "maxImages is $maxImages, at least one image has to be allowed" }

    // Previews and snapshot tests have no activity to get a result from
    if (LocalInspectionMode.current) return InactiveImagePicker

    val context by rememberUpdatedState(LocalContext.current)
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val currentAuthority by rememberUpdatedState(fileProviderAuthority)
    val currentOnImagesPicked by rememberUpdatedState(onImagesPicked)
    val currentOnError by rememberUpdatedState(onError)
    var photoPath by rememberSaveable { mutableStateOf<String?>(null) }
    var pickedUris by rememberSaveable { mutableStateOf(emptyList<Uri>()) }
    // The gallery, the camera or the question for the permission is open
    var isWaitingForResult by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(pickedUris) {
        if (pickedUris.isEmpty()) return@LaunchedEffect

        val result = loadImages(
            context = context,
            uris = pickedUris,
            maxFileSizeBytes = maxFileSizeBytes,
            compression = compression
        )
        // The photo stays, a recreated screen has to process it again
        var undeliveredFiles = result.images.filter { it.path != photoPath }

        try {
            // State that was saved in the background still has the images, so they would arrive again after a restart
            lifecycle.withStarted {
                undeliveredFiles = emptyList()
                photoPath?.let(::File)?.takeIf { photo -> photo !in result.images }?.delete()
                photoPath = null
                pickedUris = emptyList()

                if (result.images.isNotEmpty()) currentOnImagesPicked(result.images)
                result.errors.forEach(currentOnError)
            }
        } finally {
            undeliveredFiles.forEach(File::delete)
        }
    }

    val galleryLauncher = rememberLauncherForActivityResult(remember(maxImages) { PickImagesContract(maxImages) }) {
        isWaitingForResult = false
        pickedUris = it
    }

    val cameraLauncher =
        rememberLauncherForActivityResult(remember { ActivityResultContracts.TakePicture() }) { isTaken ->
            isWaitingForResult = false
            val photo = photoPath?.let(::File)
            if (isTaken && photo != null) {
                pickedUris = listOf(photo.toUri())
            } else {
                photo?.delete()
                photoPath = null
            }
        }

    val openCamera = {
        isWaitingForResult = true
        try {
            val photo = FileHelper.createTempCameraPickFile(context, PHOTO_EXTENSION)
            photoPath = photo.path
            cameraLauncher.launch(FileProvider.getUriForFile(context, currentAuthority, photo))
        } catch (e: ActivityNotFoundException) {
            isWaitingForResult = false
            photoPath?.let(::File)?.delete()
            photoPath = null
            currentOnError(ImagePickerError.AppNotFound)
        } catch (e: IOException) {
            isWaitingForResult = false
            currentOnError(ImagePickerError.FileAccessFailed)
        }
    }

    val permissionLauncher =
        rememberLauncherForActivityResult(remember { ActivityResultContracts.RequestPermission() }) { isGranted ->
            isWaitingForResult = false
            if (isGranted) openCamera() else currentOnError(ImagePickerError.CameraPermissionDenied)
        }

    return remember {
        object : ImagePicker {
            override val isProcessing: Boolean
                get() = pickedUris.isNotEmpty()

            override fun pickFromGallery() {
                if (isProcessing || isWaitingForResult) return

                isWaitingForResult = true
                try {
                    galleryLauncher.launch(Unit)
                } catch (e: ActivityNotFoundException) {
                    isWaitingForResult = false
                    currentOnError(ImagePickerError.AppNotFound)
                }
            }

            override fun takePhoto() {
                if (isProcessing || isWaitingForResult) return

                val permission = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA)
                if (permission == PackageManager.PERMISSION_GRANTED) {
                    openCamera()
                } else {
                    isWaitingForResult = true
                    permissionLauncher.launch(Manifest.permission.CAMERA)
                }
            }
        }
    }
}

private object InactiveImagePicker : ImagePicker {
    override val isProcessing: Boolean = false

    override fun pickFromGallery() {
        // Do nothing
    }

    override fun takePhoto() {
        // Do nothing
    }
}