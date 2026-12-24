package com.urlaunched.android.common.files

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream

/**
 * Copies [inputStream] into this file. When it fails, the file does not stay there half written.
 *
 * @param ensureActive is called for every part of the data and stops the copying with an exception.
 */
internal fun File.copyFrom(inputStream: InputStream, ensureActive: () -> Unit = {}) {
    try {
        outputStream().use { outputStream ->
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            var length = inputStream.read(buffer)
            while (length != -1) {
                ensureActive()
                outputStream.write(buffer, 0, length)
                length = inputStream.read(buffer)
            }
        }
    } catch (e: Throwable) {
        delete()
        throw e
    }
}

/** Runs [createFile] on the IO dispatcher. A file that a cancelled caller does not get anymore is deleted. */
internal suspend fun createFileOnIo(createFile: suspend CoroutineScope.() -> File?): File? {
    var file: File? = null

    try {
        return withContext(Dispatchers.IO) {
            createFile().also { file = it }
        }
    } catch (e: CancellationException) {
        file?.delete()
        throw e
    }
}