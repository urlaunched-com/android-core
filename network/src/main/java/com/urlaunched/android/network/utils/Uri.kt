package com.urlaunched.android.network.utils

import android.content.ContentResolver
import android.net.Uri
import com.urlaunched.android.common.files.length
import okhttp3.RequestBody
import okio.BufferedSink
import okio.source
import java.io.FileNotFoundException

fun Uri.asRequestBody(contentResolver: ContentResolver, contentType: okhttp3.MediaType? = null): RequestBody =
    object : RequestBody() {
        override fun contentType() = contentType

        override fun contentLength() = length(contentResolver)

        override fun writeTo(sink: BufferedSink) {
            // OkHttp passes only an IOException to the caller, another exception crashes the app
            val inputStream = contentResolver.openInputStream(this@asRequestBody)
                ?: throw FileNotFoundException("The content can't be opened")

            inputStream
                .source()
                .use { source -> sink.writeAll(source) }
        }
    }