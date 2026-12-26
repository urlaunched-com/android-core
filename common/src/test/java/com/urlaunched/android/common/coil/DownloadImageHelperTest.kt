package com.urlaunched.android.common.coil

import android.content.Context
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.CompletableFuture
import java.util.concurrent.CountDownLatch
import kotlin.concurrent.thread

@OptIn(ExperimentalCoroutinesApi::class)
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
    fun `only a known image extension is taken from the link`() {
        val paths = listOf("photo.webp", "photo.PNG", "photo", "image.php", "v1.2/token.eyJzdWIi", "photo.jpg%20copy")
        val extensions = paths.map { DownloadImageHelper.getImageExtension("https://example.com/$it") }

        assertEquals(listOf("webp", "PNG", "jpg", "jpg", "jpg", "jpg"), extensions)
        assertEquals("jpg", DownloadImageHelper.getImageExtension("https://example.com"))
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

    @Test
    fun `cancelled download stops and leaves no file`() = runTest {
        val isPartRead = CountDownLatch(1)
        val isCancelled = CountDownLatch(1)
        val stoppedAfter = CompletableFuture<Int>()
        thread {
            server.accept().use { socket ->
                socket.readRequest()
                val output = socket.getOutputStream()
                output.write("HTTP/1.1 200 OK\r\nConnection: close\r\n\r\n".toByteArray())
                output.write(ByteArray(PART_SIZE))
                isPartRead.countDown()
                isCancelled.await()

                var parts = 0
                try {
                    while (parts < MAX_PARTS) {
                        output.write(ByteArray(PART_SIZE))
                        parts++
                    }
                } catch (e: IOException) {
                    // The client has closed the connection
                }
                stoppedAfter.complete(parts)
            }
        }

        val job = backgroundScope.launch { download("photo.jpg") }
        runCurrent()
        isPartRead.await()
        job.cancel()
        isCancelled.countDown()

        assertTrue(stoppedAfter.get() < MAX_PARTS)
        job.join()
        assertEquals(emptyList<String>(), cacheFolder.root.list()?.toList())
    }

    @Test
    fun `finished download leaves no file when nobody waits for it anymore`() = runTest {
        respond(status = "200 OK", contentLength = 5, body = "image")
        val isCallerWaiting = CountDownLatch(1)
        every { context.cacheDir } answers {
            isCallerWaiting.await()
            cacheFolder.root
        }

        val job = backgroundScope.launch { download("photo.jpg") }
        runCurrent()
        isCallerWaiting.countDown()
        // The download ends on its own thread, but the caller gets the file only when the test scheduler runs again
        while (job.children.any()) Thread.sleep(1)
        assertEquals("image", cacheFolder.root.listFiles().orEmpty().single().readText())
        job.cancel()
        job.join()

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
                socket.readRequest()
                socket.getOutputStream().write(response.toByteArray())
            }
        }
    }

    private fun Socket.readRequest() {
        val request = getInputStream().bufferedReader()
        while (!request.readLine().isNullOrEmpty()) Unit
    }

    private companion object {
        const val PART_SIZE = 64 * 1024
        const val MAX_PARTS = 10_000
    }
}