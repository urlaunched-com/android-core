package com.urlaunched.android.common.coil

import android.content.Context
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.annotation.DelicateCoilApi
import coil3.disk.DiskCache
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.unmockkAll
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import okio.Path.Companion.toOkioPath
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.concurrent.CountDownLatch

@OptIn(DelicateCoilApi::class, ExperimentalCoroutinesApi::class)
class CoilCacheHelperTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private val context = mockk<Context>()
    private lateinit var cacheDir: File
    private lateinit var diskCache: DiskCache

    @Before
    fun setUp() {
        cacheDir = temporaryFolder.newFolder("cache")
        diskCache = DiskCache.Builder()
            .directory(File(cacheDir, "image_cache").toOkioPath())
            .maxSizeBytes(1_000)
            .build()

        every { context.cacheDir } returns cacheDir
        every { context.applicationContext } returns context
        val imageLoader = mockk<ImageLoader>()
        every { imageLoader.diskCache } returns diskCache
        SingletonImageLoader.setUnsafe(imageLoader)
    }

    @After
    fun tearDown() {
        SingletonImageLoader.reset()
        unmockkAll()
    }

    @Test
    fun `cached image is copied and stays in the cache`() = runTest {
        val url = "https://example.com/v1.2/photo.png?size=100.5"
        putIntoCache(url)

        val file = CoilCacheHelper.extractImageFromCachesOrDownloadFile(context, url)

        assertEquals("image", file?.readText())
        assertEquals("png", file?.extension)
        assertNotNull(diskCache.openSnapshot(url)?.use { it.data })
    }

    @Test
    fun `cached image has the requested extension`() = runTest {
        putIntoCache("https://example.com/photo")

        val file = CoilCacheHelper.extractImageFromCachesOrDownloadFile(context, "https://example.com/photo", "webp")

        assertEquals("image", file?.readText())
        assertEquals("webp", file?.extension)
    }

    @Test
    fun `copied image leaves no file when nobody waits for it anymore`() = runTest {
        val url = "https://example.com/photo.png"
        putIntoCache(url)
        val copiedFiles = { cacheDir.listFiles().orEmpty().filter { it.isFile } }
        val isCallerWaiting = CountDownLatch(1)
        every { context.cacheDir } answers {
            isCallerWaiting.await()
            cacheDir
        }

        val job = backgroundScope.launch { CoilCacheHelper.extractImageFromCachesOrDownloadFile(context, url) }
        runCurrent()
        isCallerWaiting.countDown()
        // The copy ends on its own thread, but the caller gets it only when the test scheduler runs again
        while (job.children.any()) Thread.sleep(1)
        assertEquals("image", copiedFiles().single().readText())
        job.cancel()
        job.join()

        assertEquals(emptyList<File>(), copiedFiles())
    }

    @Test
    fun `cached image can be replaced after it was copied`() = runTest {
        val url = "https://example.com/photo.png"
        putIntoCache(url)
        CoilCacheHelper.extractImageFromCachesOrDownloadFile(context, url)

        // An open snapshot blocks every later change of the entry
        assertNotNull(diskCache.openEditor(url)?.abort())
    }

    @Test
    fun `image that is not in the cache is downloaded`() = runTest {
        val url = "https://example.com/photo.png"
        val downloadedFile = File(cacheDir, "downloaded.png")
        mockkObject(DownloadImageHelper)
        coEvery { DownloadImageHelper.downloadImage(url, context) } returns downloadedFile

        assertSame(downloadedFile, CoilCacheHelper.extractImageFromCachesOrDownloadFile(context, url))
    }

    private fun putIntoCache(url: String) {
        val editor = checkNotNull(diskCache.openEditor(url))
        editor.data.toFile().writeText("image")
        editor.metadata.toFile().writeText("metadata")
        editor.commit()
    }
}