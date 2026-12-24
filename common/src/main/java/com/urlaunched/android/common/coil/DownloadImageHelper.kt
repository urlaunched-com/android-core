package com.urlaunched.android.common.coil

import android.content.Context
import com.urlaunched.android.common.files.copyFrom
import com.urlaunched.android.common.files.createFileOnIo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ensureActive
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

object DownloadImageHelper {
    private const val DEFAULT_IMAGE_EXTENSION = "jpg"
    private val imageExtensions = setOf("jpg", "jpeg", "png", "webp", "gif", "bmp", "heic", "heif", "avif", "svg")
    private const val CONNECT_TIMEOUT_MILLIS = 15_000
    private const val READ_TIMEOUT_MILLIS = 30_000

    suspend fun downloadImage(mediaLink: String, context: Context, extension: String? = null): File? = createFileOnIo {
        try {
            val connection = URL(mediaLink).openConnection() as HttpURLConnection
            connection.connectTimeout = CONNECT_TIMEOUT_MILLIS
            connection.readTimeout = READ_TIMEOUT_MILLIS

            try {
                if (connection.responseCode !in 200..299) {
                    throw IOException("HTTP ${connection.responseCode}")
                }

                val fileSuffix = ".${extension ?: getImageExtension(mediaLink)}"
                connection.inputStream.use { inputStream ->
                    File.createTempFile("temp_cached_image", fileSuffix, context.cacheDir).apply {
                        copyFrom(inputStream, ensureActive = { ensureActive() })
                    }
                }
            } finally {
                connection.disconnect()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    // The last dot of a link is not always followed by an extension
    internal fun getImageExtension(link: String): String = File(link.substringBefore('?').substringBefore('#'))
        .extension
        .takeIf { it.lowercase() in imageExtensions }
        ?: DEFAULT_IMAGE_EXTENSION
}