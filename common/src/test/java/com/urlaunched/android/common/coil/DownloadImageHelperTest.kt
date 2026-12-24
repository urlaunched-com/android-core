package com.urlaunched.android.common.coil

import android.content.Context
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.net.InetAddress
import java.net.ServerSocket
import kotlin.concurrent.thread

class DownloadImageHelperTest {
    @get:Rule
    val cacheFolder = TemporaryFolder()

    private val context = mockk<Context>()
    private val server = ServerSocket(0, 1, InetAddress.getLoopbackAddress())

    @Before
    fun setUp() {
        every { context.cacheDir } returns cacheFolder.root
    }

    @After
    fun tearDown() {
        server.close()
    }

    @Test
    fun `image is downloaded into a temporary file`() = runTest {
        respond(status = "200 OK", contentLength = 5, body = "image")

        val file = download("photo.jpg")

        assertEquals("image", file?.readText())
        assertEquals("jpg", file?.extension)
        assertEquals(cacheFolder.root, file?.parentFile)
    }

    @Test
    fun `extension is taken from the link`() = runTest {
        respond(status = "200 OK", contentLength = 5, body = "image")

        assertEquals("png", download("v1.2/photo.png?size=100.5")?.extension)
    }

    @Test
    fun `link without an extension gives a jpg`() = runTest {
        respond(status = "200 OK", contentLength = 5, body = "image")

        assertEquals("jpg", download("photo")?.extension)
    }

    @Test
    fun `body of an answer that is not successful is not an image`() = runTest {
        // A redirect to another protocol is not followed
        respond(status = "302 Found\r\nLocation: https://example.com", contentLength = 4, body = "html")

        assertNull(download("photo.jpg"))
        assertEquals(emptyList<String>(), cacheFolder.root.list()?.toList())
    }

    @Test
    fun `interrupted download leaves no file`() = runTest {
        respond("HTTP/1.1 200 OK\r\nTransfer-Encoding: chunked\r\nConnection: close\r\n\r\n64\r\npart")

        assertNull(download("photo.jpg"))
        assertEquals(emptyList<String>(), cacheFolder.root.list()?.toList())
    }

    private suspend fun download(path: String) = DownloadImageHelper.downloadImage(
        mediaLink = "http://${server.inetAddress.hostAddress}:${server.localPort}/$path",
        context = context
    )

    private fun respond(status: String, contentLength: Int, body: String) = respond(
        "HTTP/1.1 $status\r\nContent-Length: $contentLength\r\nConnection: close\r\n\r\n$body"
    )

    private fun respond(response: String) {
        thread {
            server.accept().use { socket ->
                val request = socket.getInputStream().bufferedReader()
                while (!request.readLine().isNullOrEmpty()) Unit

                socket.getOutputStream().write(response.toByteArray())
            }
        }
    }
}