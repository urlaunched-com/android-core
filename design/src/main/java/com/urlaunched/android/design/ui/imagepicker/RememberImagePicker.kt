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
 * called if the user picks nothing.
 * @param onError called once for each kind of error. The images without an error still come to [onImagesPicked].
 * @param maxImages how many images the user can pick in the gallery at once, at most
 * `MediaStore.getPickImagesMaxLimit()`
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
    // Previews and snapshot tests have no activity to get a result from
    if (LocalInspectionMode.current) return InactiveImagePicker

    val context = LocalContext.current
    val currentOnImagesPicked by rememberUpdatedState(onImagesPicked)
    val currentOnError by rememberUpdatedState(onError)
    var photoPath by rememberSaveable { mutableStateOf<String?>(null) }
    var pickedUris by rememberSaveable { mutableStateOf(emptyList<Uri>()) }

    LaunchedEffect(pickedUris) {
        if (pickedUris.isEmpty()) return@LaunchedEffect

        val result = loadImages(
            context = context,
            uris = pickedUris,
            maxFileSizeBytes = maxFileSizeBytes,
            compression = compression
        )
        photoPath?.let(::File)?.takeIf { photo -> photo !in result.images }?.delete()
        photoPath = null
        pickedUris = emptyList()

        if (result.images.isNotEmpty()) currentOnImagesPicked(result.images)
        result.errors.forEach(currentOnError)
    }

    val galleryLauncher = rememberLauncherForActivityResult(remember(maxImages) { PickImagesContract(maxImages) }) {
        pickedUris = it
    }

    val cameraLauncher =
        rememberLauncherForActivityResult(remember { ActivityResultContracts.TakePicture() }) { isTaken ->
            val photo = photoPath?.let(::File)
            if (isTaken && photo != null) {
                pickedUris = listOf(photo.toUri())
            } else {
                photo?.delete()
                photoPath = null
            }
        }

    val openCamera = {
        try {
            val photo = FileHelper.createTempCameraPickFile(context, PHOTO_EXTENSION)
            photoPath = photo.path
            cameraLauncher.launch(FileProvider.getUriForFile(context, fileProviderAuthority, photo))
        } catch (e: ActivityNotFoundException) {
            photoPath?.let(::File)?.delete()
            photoPath = null
            currentOnError(ImagePickerError.AppNotFound)
        } catch (e: IOException) {
            currentOnError(ImagePickerError.FileAccessFailed)
        }
    }

    val permissionLauncher =
        rememberLauncherForActivityResult(remember { ActivityResultContracts.RequestPermission() }) { isGranted ->
            if (isGranted) openCamera() else currentOnError(ImagePickerError.CameraPermissionDenied)
        }

    return object : ImagePicker {
        override val isProcessing: Boolean
            get() = pickedUris.isNotEmpty()

        override fun pickFromGallery() {
            if (isProcessing) return

            try {
                galleryLauncher.launch(Unit)
            } catch (e: ActivityNotFoundException) {
                currentOnError(ImagePickerError.AppNotFound)
            }
        }

        override fun takePhoto() {
            if (isProcessing) return

            val permission = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA)
            if (permission == PackageManager.PERMISSION_GRANTED) {
                openCamera()
            } else {
                permissionLauncher.launch(Manifest.permission.CAMERA)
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