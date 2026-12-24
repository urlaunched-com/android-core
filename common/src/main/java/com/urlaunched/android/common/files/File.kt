package com.urlaunched.android.common.files

import java.io.File
import java.io.IOException
import java.io.InputStream

/** Copies [inputStream] into this file and closes the stream. When it fails, the file does not stay there half written. */
internal fun File.writeAndClose(inputStream: InputStream) {
    try {
        inputStream.use { input ->
            outputStream().use { output -> input.copyTo(output) }
        }
    } catch (e: IOException) {
        delete()
        throw e
    }
}