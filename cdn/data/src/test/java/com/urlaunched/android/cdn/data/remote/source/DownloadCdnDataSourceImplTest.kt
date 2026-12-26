package com.urlaunched.android.cdn.data.remote.source

import com.urlaunched.android.cdn.data.remote.api.CdnMediaApi
import com.urlaunched.android.cdn.models.domain.download.DownloadException
import com.urlaunched.android.cdn.models.domain.download.DownloadState
import com.urlaunched.android.cdn.models.domain.download.DownloadableCdnDomainModel
import com.urlaunched.android.cdn.models.remote.download.GenerateDownloadLinkRemoteModel
import com.urlaunched.android.common.response.ErrorCodes
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.Call
import okhttp3.EventListener
import okhttp3.OkHttpClient
import okhttp3.ResponseBody.Companion.toResponseBody
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import retrofit2.Response
import java.io.File
import java.io.IOException
import java.net.UnknownHostException
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.TimeUnit

class DownloadCdnDataSourceImplTest {
    @get:Rule
    val server = MockWebServer()

    @get:Rule
    val folder = TemporaryFolder()

    private var generateDownloadLink: suspend () -> Response<GenerateDownloadLinkRemoteModel> = {
        error("Not expected")
    }
    private var requestThread: Thread? = null

    @Volatile
    private var isCallFailed = false

    private val dataSource = DownloadCdnDataSourceImpl(
        cdnMediaApi = object : CdnMediaApi {
            override suspend fun generateDownloadLink(mediaId: Int) = generateDownloadLink()
        },
        okHttpClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                requestThread = Thread.currentThread()
                chain.proceed(chain.request())
            }
            .eventListener(object : EventListener() {
                override fun callFailed(call: Call, ioe: IOException) {
                    isCallFailed = true
                }
            })
            .build()
    )

    @Test
    fun `file is downloaded with its progress`() {
        val content = "a".repeat(20 * 1024)
        server.enqueue(MockResponse().setBody(content))

        val states = download("/1/video.mp4")

        val file = File(folder.root, "file.mp4")
        assertEquals(DownloadState.Downloading(0), states.first())
        assertEquals(DownloadState.Finished(progress = 20, file = file), states.last())
        assertTrue(states.drop(1).dropLast(1).all { it is DownloadState.Downloading })
        assertEquals(content, file.readText())
    }

    @Test
    fun `progress has the size of the whole file`() {
        // Bytes to KB
        mapOf(20 * 1024 to 20L, 1500 to 2L, 7 to 1L).forEach { (size, total) ->
            server.enqueue(MockResponse().setBody("a".repeat(size)))

            val states = download("/1/video.mp4").filterIsInstance<DownloadState.Downloading>()

            assertEquals(null, states.first().total)
            assertEquals(setOf(total), states.drop(1).map { it.total }.toSet())
            assertTrue(states.drop(1).all { it.progress <= total })
        }
    }

    @Test
    fun `size that the server does not tell is null`() {
        server.enqueue(MockResponse().setChunkedBody("a".repeat(20 * 1024), 1024))

        val states = download("/1/video.mp4").filterIsInstance<DownloadState.Downloading>()

        assertTrue(states.size > 1)
        assertTrue(states.all { it.total == null })
    }

    @Test
    fun `private file is downloaded with the signed link`() {
        generateDownloadLink = { Response.success(GenerateDownloadLinkRemoteModel(url("/key.pdf?X-Signature=a.b"))) }
        server.enqueue(MockResponse().setBody("content"))

        val state = downloadPrivate().last()

        assertEquals(DownloadState.Finished(progress = 0, file = File(folder.root, "file.pdf")), state)
        assertEquals("/key.pdf?X-Signature=a.b", server.takeRequest().path)
    }

    @Test
    fun `extension comes from the last path segment`() {
        mapOf(
            "/1/video.mp4" to "file.mp4",
            "/1/archive.tar.gz" to "file.gz",
            "/1/video.mp4?name=a.b/../c.exe" to "file.mp4",
            "/1/video.mp4#a.b" to "file.mp4",
            "/1.2/video" to "file",
            "/eyJidWNrZXQiOiJ/hLmIuYyJ9" to "file",
            "/1/video." to "file",
            "/1/video.mp4/../../evil" to "file",
            "/1/video.%2E%2E%2Fevil" to "file.%2E%2E%2Fevil",
            "/" to "file"
        ).forEach { (path, fileName) ->
            server.enqueue(MockResponse().setBody("content"))

            val state = download(path).last()

            assertEquals(path, DownloadState.Finished(0, File(folder.root, fileName)), state)
        }
    }

    @Test
    fun `error keeps the HTTP code and does not have the link`() {
        generateDownloadLink = { Response.success(GenerateDownloadLinkRemoteModel(url("/key.pdf?X-Signature=secret"))) }
        val existingFile = folder.newFile("file.pdf").apply { writeText("old") }
        server.enqueue(MockResponse().setStatus("HTTP/1.1 403 Forbidden"))

        val error = downloadPrivate().last().requireError()

        assertEquals(403, (error as DownloadException).code)
        assertEquals("Forbidden", error.message)
        assertFalse(error.stackTraceToString().contains("secret"))
        assertEquals("old", existingFile.readText())
    }

    @Test
    fun `error of the signed link keeps its code`() {
        generateDownloadLink = { Response.error(404, "".toResponseBody()) }
        assertEquals(404, (downloadPrivate().single().requireError() as DownloadException).code)

        generateDownloadLink = { throw UnknownHostException("no host") }
        val error = downloadPrivate().single().requireError() as DownloadException
        assertEquals(ErrorCodes.INTERNET_CONNECTION_ERROR, error.code)
        assertEquals("no host", error.message)
    }

    @Test
    fun `missing body is an error`() {
        server.enqueue(MockResponse().setResponseCode(204))

        val states = download("/1/video.mp4")

        assertTrue(states.toString(), states.last() is DownloadState.Failed)
        assertEquals(emptyList<File>(), folder.files())
    }

    @Test
    fun `partial file is deleted`() {
        server.enqueue(
            MockResponse()
                .setBody("a".repeat(1024 * 1024))
                .setSocketPolicy(SocketPolicy.DISCONNECT_DURING_RESPONSE_BODY)
        )

        val states = download("/1/video.mp4")

        assertTrue(states.toString(), states.last() is DownloadState.Failed)
        assertEquals(emptyList<File>(), folder.files())
    }

    @Test
    fun `wrong link is an error`() {
        val states = runBlocking { dataSource.downloadFile(public("not a link"), path()).toList() }

        assertTrue(states.toString(), states.last() is DownloadState.Failed)
    }

    @Test
    fun `cancelled download stops at once and leaves nothing`() = runBlocking {
        server.enqueue(MockResponse().setBody("a".repeat(100 * 1024)).throttleBody(16 * 1024, 5, TimeUnit.SECONDS))
        val states = CopyOnWriteArrayList<DownloadState>()

        val job = launch(Dispatchers.Default) {
            dataSource.downloadFile(public(url("/1/video.mp4")), path()).collect(states::add)
        }
        withTimeout(5_000) { while (states.size < 2) delay(10) }
        withTimeout(2_000) { job.cancelAndJoin() }

        assertTrue(states.toString(), states.all { it is DownloadState.Downloading })
        assertEquals(emptyList<File>(), folder.files())
    }

    @Test
    fun `slow collector does not stop the download`() {
        server.enqueue(MockResponse().setBody("a".repeat(LARGE_FILE_SIZE)))

        val states = collectAfter { File(folder.root, "file.mp4").length() == LARGE_FILE_SIZE.toLong() }

        assertEquals(DownloadState.Downloading(0), states.first())
        assertEquals(
            DownloadState.Finished(progress = LARGE_FILE_SIZE / 1024L, file = File(folder.root, "file.mp4")),
            states.last()
        )
    }

    @Test
    fun `slow collector gets the error of the download`() {
        server.enqueue(
            MockResponse()
                .setBody("a".repeat(2 * LARGE_FILE_SIZE))
                .setSocketPolicy(SocketPolicy.DISCONNECT_DURING_RESPONSE_BODY)
        )

        // The call fails after the file was created. The file itself can come and go between two checks
        val states = collectAfter { isCallFailed && folder.files().isEmpty() }

        assertEquals(DownloadState.Downloading(0), states.first())
        assertTrue(states.toString(), states.last() is DownloadState.Failed)
    }

    @Test
    fun `collector can stop earlier`() = runBlocking {
        server.enqueue(MockResponse().setBody("content"))

        val state = dataSource.downloadFile(public(url("/1/video.mp4")), path()).first()

        assertEquals(DownloadState.Downloading(0), state)
    }

    @Test
    fun `cancellation is not a failed download`() {
        generateDownloadLink = { throw CancellationException("cancelled") }

        assertThrows(CancellationException::class.java) { downloadPrivate() }
    }

    @Test
    fun `download does not block the thread of the collector`() {
        server.enqueue(MockResponse().setBody("content"))

        download("/1/video.mp4")

        assertNotEquals(Thread.currentThread(), requestThread)
    }

    private fun download(path: String) = runBlocking {
        dataSource.downloadFile(public(url(path)), path()).toList()
    }

    /** The collector doesn't take the next state until the [condition] is met. */
    private fun collectAfter(condition: () -> Boolean): List<DownloadState> = runBlocking {
        val states = mutableListOf<DownloadState>()

        dataSource.downloadFile(public(url("/1/video.mp4")), path()).collect { state ->
            if (states.isEmpty()) {
                withTimeout(5_000) { while (!condition()) delay(1) }
                // The download needs a moment to come to the full buffer with its last state
                delay(100)
            }
            states += state
        }

        states
    }

    private fun downloadPrivate() = runBlocking {
        dataSource.downloadFile(DownloadableCdnDomainModel.Private(id = 1, link = "", sizeKb = null), path()).toList()
    }

    private fun public(link: String) = DownloadableCdnDomainModel.Public(id = 1, link = link, sizeKb = null)

    // The path is not parsed by OkHttp here, because the links come from the server as they are
    private fun url(path: String) = "http://${server.hostName}:${server.port}$path"

    private fun path() = File(folder.root, "file").path

    private fun DownloadState.requireError() = requireNotNull((this as DownloadState.Failed).error)

    private fun TemporaryFolder.files() = root.listFiles().orEmpty().toList()

    private companion object {
        const val LARGE_FILE_SIZE = 4 * 1024 * 1024
    }
}