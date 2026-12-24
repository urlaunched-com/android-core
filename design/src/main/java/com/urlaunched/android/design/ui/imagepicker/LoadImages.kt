package com.urlaunched.android.design.ui.imagepicker

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import androidx.core.net.toFile
import com.urlaunched.android.common.compression.CompressImageUtil
import com.urlaunched.android.common.files.FilePickerHelper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Copies and compresses the images one by one, so that only one bitmap is in the memory. When it is cancelled, it deletes
 * the files that it has created.
 */
internal suspend fun loadImages(
    context: Context,
    uris: List<Uri>,
    maxFileSizeBytes: Long,
    compression: ImageCompression?
): LoadedImages {
    val createdFiles = mutableListOf<File>()

    // A result that is ready is lost too if the caller is cancelled before it comes back from the dispatcher
    return try {
        withContext(Dispatchers.IO) {
            loadImages(context, uris, maxFileSizeBytes, compression, createdFiles)
        }
    } catch (e: CancellationException) {
        createdFiles.forEach(File::delete)
        throw e
    }
}

private fun CoroutineScope.loadImages(
    context: Context,
    uris: List<Uri>,
    maxFileSizeBytes: Long,
    compression: ImageCompression?,
    createdFiles: MutableList<File>
): LoadedImages {
    val errors = mutableSetOf<ImagePickerError>()
    val images = uris.mapNotNull { uri ->
        ensureActive()

        val isPhoto = uri.scheme == ContentResolver.SCHEME_FILE
        val source = if (isPhoto) {
            uri.toFile()
        } else {
            FilePickerHelper.createFileFromUri(context, uri)?.also(createdFiles::add)
        }
        ensureActive()

        val image = when {
            source == null || source.length() == 0L -> null.also { errors += ImagePickerError.FileAccessFailed }
            source.length() > maxFileSizeBytes -> null.also { errors += ImagePickerError.TooLarge(maxFileSizeBytes) }
            compression == null -> source
            else -> compress(context, source, compression).also {
                if (it == null) errors += ImagePickerError.CompressionFailed else createdFiles += it
            }
        }

        // A photo has no other copy and is needed again if the screen is recreated before this result arrives
        if (image != source && !isPhoto) source?.delete()
        image
    }

    return LoadedImages(images = images, errors = errors)
}

private fun compress(context: Context, image: File, compression: ImageCompression): File? = try {
    CompressImageUtil.compressImage(
        input = image,
        context = context,
        targetSize = compression.targetSizeBytes,
        minWidth = compression.minWidth,
        minHeight = compression.minHeight
    )
} catch (e: Exception) {
    e.printStackTrace()
    null
} catch (e: OutOfMemoryError) {
    // Large images are decoded smaller, but the memory of the app can be nearly full already
    e.printStackTrace()
    null
}