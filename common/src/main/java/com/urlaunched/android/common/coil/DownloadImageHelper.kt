package com.urlaunched.android.common.coil

import android.content.Context
import com.urlaunched.android.common.files.writeAndClose
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

object DownloadImageHelper {
    private const val DEFAULT_IMAGE_EXTENSION = "jpg"
    private const val CONNECT_TIMEOUT_MILLIS = 15_000
    private const val READ_TIMEOUT_MILLIS = 30_000

    suspend fun downloadImage(mediaLink: String, context: Context, extension: String? = null): File? =
        withContext(Dispatchers.IO) {
            try {
                val connection = URL(mediaLink).openConnection() as HttpURLConnection
                connection.connectTimeout = CONNECT_TIMEOUT_MILLIS
                connection.readTimeout = READ_TIMEOUT_MILLIS

                try {
                    if (connection.responseCode !in 200..299) {
                        throw IOException("HTTP ${connection.responseCode}")
                    }

                    val fileSuffix = ".${extension ?: getImageExtension(mediaLink)}"
                    File.createTempFile("temp_cached_image", fileSuffix, context.cacheDir).apply {
                        writeAndClose(connection.inputStream)
                    }
                } finally {
                    connection.disconnect()
                }
            } catch (e: Exception) {
                e.printStackTrace()
                null
            }
        }

    internal fun getImageExtension(link: String): String =
        File(link.substringBefore('?').substringBefore('#')).extension.ifEmpty { DEFAULT_IMAGE_EXTENSION }
}