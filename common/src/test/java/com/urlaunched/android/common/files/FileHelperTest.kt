package com.urlaunched.android.common.files

import android.content.Context
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class FileHelperTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private val context = mockk<Context>()
    private lateinit var cacheDir: File

    @Before
    fun setUp() {
        cacheDir = temporaryFolder.newFolder("cache")
        every { context.cacheDir } returns cacheDir
    }

    @Test
    fun `only temporary files of the library are deleted`() {
        listOf(".jpg", "jpg", "_small.jpg", ".photo.2026.jpg").forEach { FileHelper.createTempFile(context, it) }
        File(cacheDir, "temp_cached_image1234567890123456789.jpg").createNewFile()
        val otherFiles = listOf("photo_temp_1.jpg", "temp_avatar.jpg", "temp_2_draft.jpg", "photo.jpg")
        otherFiles.forEach { File(cacheDir, it).createNewFile() }
        File(cacheDir, "temp_3").mkdir()

        FileHelper.deleteTempFilesFromCache(context)

        assertEquals((otherFiles + "temp_3").sorted(), cacheDir.list()?.sorted())
    }

    @Test
    fun `file is moved with its content`() {
        val content = ByteArray(3_000_000) { it.toByte() }
        val source = File(cacheDir, "source").apply { writeBytes(content) }
        val outputDir = File(temporaryFolder.root, "output").apply { mkdir() }
        var isSuccess = false

        FileHelper.moveFileToDirectory(
            filePrefix = "photo",
            path = source.path,
            onSuccess = { isSuccess = true },
            fileExtension = ".jpg",
            outputDir = outputDir
        )

        val movedFile = outputDir.listFiles().orEmpty().single()
        assertTrue(isSuccess)
        assertFalse(source.exists())
        assertTrue(movedFile.name.matches(Regex("""photo_\d+\.jpg""")))
        assertArrayEquals(content, movedFile.readBytes())
    }

    @Test
    fun `file is moved into a directory that does not exist yet`() {
        val source = File(cacheDir, "source").apply { writeText("content") }
        val outputDir = File(temporaryFolder.root, "new/output")

        FileHelper.moveFileToDirectory(
            filePrefix = "photo",
            path = source.path,
            fileExtension = ".jpg",
            outputDir = outputDir
        )

        assertEquals("content", outputDir.listFiles().orEmpty().single().readText())
    }

    @Test
    fun `failed move keeps the output directory clean and does not call onSuccess`() {
        val outputDir = File(temporaryFolder.root, "output").apply { mkdir() }
        var isSuccess = false

        FileHelper.moveFileToDirectory(
            filePrefix = "photo",
            path = File(cacheDir, "missing").path,
            onSuccess = { isSuccess = true },
            fileExtension = ".jpg",
            outputDir = outputDir
        )

        assertFalse(isSuccess)
        assertEquals(emptyList<String>(), outputDir.list()?.toList())
    }

    @Test
    fun `folder for videos is created under both names`() {
        val path = FileHelper.getVideoDownloadFolderPath(context)

        assertTrue(File(path).isDirectory)
        @Suppress("DEPRECATION")
        assertEquals(path, FileHelper.getVideDownloadFolderPath(context))
    }

    @Test
    fun `clearing a directory reports a file that is still there`() {
        val directory = File(cacheDir, "media").apply { mkdir() }
        File(directory, "first.jpg").createNewFile()
        assertTrue(FileHelper.clearDirectory(cacheDir, "media"))
        assertEquals(0, directory.list()?.size)

        File(directory, "nested/file.jpg").apply { parentFile?.mkdir() }.createNewFile()
        File(directory, "second.jpg").createNewFile()
        assertFalse(FileHelper.clearDirectory(cacheDir, "media"))
        assertEquals(listOf("nested"), directory.list()?.toList())
    }
}