package com.urlaunched.android.tempattachment.data.repository

import android.content.ContentResolver
import android.content.Context
import android.content.res.AssetFileDescriptor
import android.graphics.Bitmap
import android.net.Uri
import com.urlaunched.android.common.files.MediaType
import com.urlaunched.android.common.response.ErrorData
import com.urlaunched.android.common.response.Response
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.OutputStream

class TempAttachmentsRepositoryImplTest {
    @get:Rule
    val server = MockWebServer()

    @get:Rule
    val folder = TemporaryFolder()

    private val resolver = mockk<ContentResolver>()
    private val repository = TempAttachmentsRepositoryImpl(
        tempAttachmentsRemoteDataSource = mockk(),
        okHttpClient = OkHttpClient(),
        context = mockk<Context> { every { contentResolver } returns resolver }
    )
    private val bitmap = mockk<Bitmap>()
    private val uri = mockk<Uri>()

    @Before
    fun writeFormatToStream() {
        every { bitmap.compress(any(), any(), any()) } answers {
            thirdArg<OutputStream>().write("${firstArg<Bitmap.CompressFormat>()} ${secondArg<Int>()}".toByteArray())
            true
        }
    }

    @Test
    fun `bitmap has the declared format`() {
        checkBitmap(mimeType = "image/jpeg", format = "JPEG", contentType = "image/jpeg")
        checkBitmap(mimeType = "image/png", format = "PNG", contentType = "image/png")
        checkBitmap(mimeType = "image/webp", format = "WEBP", contentType = "image/webp")
        checkBitmap(mimeType = "IMAGE/PNG", format = "PNG", contentType = "image/png")
    }

    @Test
    fun `bitmap of any other type is a JPEG`() {
        listOf("image/*", "image/jpg", "image/heic", "*/*", "wrong").forEach { mimeType ->
            checkBitmap(mimeType = mimeType, format = "JPEG", contentType = "image/jpeg")
        }
    }

    @Test
    fun `bitmap that can not be compressed is not uploaded`() {
        every { bitmap.compress(any(), any(), any()) } returns false

        val response = runBlocking {
            repository.uploadBitmapToPresignedUrl(createMediaType("image/png"), bitmap, url(), 100)
        }

        assertTrue(response is Response.Error)
        assertEquals(0, server.requestCount)
    }

    @Test
    fun `file is uploaded with its type`() {
        server.enqueue(MockResponse())
        val file = folder.newFile("video.mp4").apply { writeText("content") }

        val response = runBlocking { repository.uploadFileToPresignedUrl(createMediaType("video/mp4"), file, url()) }
        val request = server.takeRequest()

        assertEquals(Response.Success(Unit), response)
        assertEquals("PUT", request.method)
        assertEquals("video/mp4", request.getHeader("Content-Type"))
        assertEquals("content", request.body.readUtf8())
    }

    @Test
    fun `uri is uploaded with its type`() {
        server.enqueue(MockResponse())
        every { resolver.openAssetFileDescriptor(uri, any()) } returns mockk<AssetFileDescriptor>(relaxed = true) {
            every { length } returns 7
        }
        every { resolver.openInputStream(uri) } returns "content".byteInputStream()

        val response = runBlocking { repository.uploadFileToPresignedUrl(createMediaType("image/png"), uri, url()) }
        val request = server.takeRequest()

        assertEquals(Response.Success(Unit), response)
        assertEquals("image/png", request.getHeader("Content-Type"))
        assertEquals("content", request.body.readUtf8())
    }

    @Test
    fun `error keeps the HTTP code`() {
        server.enqueue(MockResponse().setStatus("HTTP/1.1 403 Forbidden"))

        val response = runBlocking {
            repository.uploadFileToPresignedUrl(createMediaType("image/png"), folder.newFile(), url())
        }

        assertEquals(Response.Error<Unit>(ErrorData(code = 403, message = "Forbidden")), response)
    }

    @Test
    fun `wrong link is an error for every source`() {
        val mediaType = createMediaType("image/png")

        val responses = runBlocking {
            listOf(
                repository.uploadBitmapToPresignedUrl(mediaType, bitmap, "wrong", 100),
                repository.uploadFileToPresignedUrl(mediaType, uri, "wrong"),
                repository.uploadFileToPresignedUrl(mediaType, folder.newFile(), "wrong")
            )
        }

        assertTrue(responses.toString(), responses.all { it is Response.Error })
    }

    private fun checkBitmap(mimeType: String, format: String, contentType: String) {
        server.enqueue(MockResponse())

        val response = runBlocking {
            repository.uploadBitmapToPresignedUrl(createMediaType(mimeType), bitmap, url(), compress = 80)
        }
        val request = server.takeRequest()

        assertEquals(mimeType, Response.Success(Unit), response)
        assertEquals(mimeType, contentType, request.getHeader("Content-Type"))
        assertEquals(mimeType, "$format 80", request.body.readUtf8())
    }

    private fun url() = server.url("/upload").toString()

    private fun createMediaType(mimeType: String) = object : MediaType {
        override val mimeType = mimeType
        override val extraMimeTypes = emptyList<String>()
    }
}