package com.urlaunched.android.network.utils

import android.content.ContentResolver
import android.net.Uri
import io.mockk.every
import io.mockk.mockk
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.FileNotFoundException

class UriTest {
    private val contentResolver = mockk<ContentResolver>()
    private val uri = mockk<Uri>()

    @Test
    fun `content is written to the request`() {
        every { contentResolver.openInputStream(uri) } returns "content".byteInputStream()
        val sink = Buffer()

        uri.asRequestBody(contentResolver).writeTo(sink)

        assertEquals("content", sink.readUtf8())
    }

    // OkHttp passes only an IOException to the caller of an asynchronous request, another exception crashes the app
    @Test
    fun `content that can not be opened is an IOException`() {
        every { contentResolver.openInputStream(uri) } returns null

        assertThrows(FileNotFoundException::class.java) { uri.asRequestBody(contentResolver).writeTo(Buffer()) }
    }
}