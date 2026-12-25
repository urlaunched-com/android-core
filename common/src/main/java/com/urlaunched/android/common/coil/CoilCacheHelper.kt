package com.urlaunched.android.common.coil

import android.content.Context
import android.graphics.Color
import androidx.core.graphics.drawable.toDrawable
import coil3.asImage
import coil3.decode.DecodeResult
import coil3.decode.Decoder
import coil3.disk.DiskCache
import coil3.imageLoader
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.ImageResult
import coil3.request.allowHardware
import com.urlaunched.android.common.files.FileHelper
import com.urlaunched.android.common.files.copyFrom
import com.urlaunched.android.common.files.createFileOnIo
import kotlinx.coroutines.ensureActive
import java.io.File
import java.io.IOException

object CoilCacheHelper {
    suspend fun extractImageFromCachesOrDownloadFile(
        context: Context,
        imageUrl: String,
        extension: String? = null
    ): File? {
        val imageLoader = context.applicationContext.imageLoader
        val request = ImageRequest.Builder(context)
            .data(imageUrl)
            .build()
        val cacheKey = request.diskCacheKey ?: imageUrl

        return imageLoader.diskCache?.copyToTempFile(
            context = context,
            key = cacheKey,
            extension = extension ?: DownloadImageHelper.getImageExtension(imageUrl)
        ) ?: DownloadImageHelper.downloadImage(
            mediaLink = imageUrl,
            context = context,
            extension = extension
        )
    }

    // The file in the cache belongs to Coil: it can not be moved and may be deleted at any time
    private suspend fun DiskCache.copyToTempFile(context: Context, key: String, extension: String): File? =
        createFileOnIo {
            try {
                openSnapshot(key)?.use { snapshot ->
                    snapshot.data.toFile().inputStream().use { inputStream ->
                        FileHelper.createTempFile(context, ".$extension").apply {
                            copyFrom(inputStream, ensureActive = { ensureActive() })
                        }
                    }
                }
            } catch (e: IOException) {
                e.printStackTrace()
                null
            }
        }

    // https://coil-kt.github.io/coil/getting_started/#preloading
    fun scheduleImagePreload(context: Context, imageUrl: String) {
        val imageLoader = context.applicationContext.imageLoader
        val request = ImageRequest.Builder(context)
            .data(imageUrl)
            // Disable reading from/writing to the memory cache.
            .memoryCachePolicy(CachePolicy.DISABLED)
            // Set a custom `Decoder.Factory` that skips the decoding step.
            .decoderFactory { _, _, _ ->
                Decoder { DecodeResult(Color.BLACK.toDrawable().asImage(), false) }
            }
            .build()
        imageLoader.enqueue(request)
    }

    suspend fun preloadImage(context: Context, imageUrl: String): ImageResult {
        val imageLoader = context.applicationContext.imageLoader
        val request = ImageRequest.Builder(context)
            .data(imageUrl)
            .allowHardware(false)
            // Disable reading from/writing to the memory cache.
            .memoryCachePolicy(CachePolicy.DISABLED)
            // Set a custom `Decoder.Factory` that skips the decoding step.
            .decoderFactory { _, _, _ ->
                Decoder { DecodeResult(Color.BLACK.toDrawable().asImage(), false) }
            }
            .build()

        return imageLoader.execute(request)
    }
}