package com.urlaunched.android.common.files

import android.content.ContentResolver
import android.content.Context
import android.database.Cursor
import android.net.Uri
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.IOException
import java.io.InputStream

class FilePickerHelperTest {
    @get:Rule
    val cacheFolder = TemporaryFolder()

    private val uri = mockk<Uri>()
    private val contentResolver = mockk<ContentResolver>()
    private val context = mockk<Context>()

    @Before
    fun setUp() {
        every { context.cacheDir } returns cacheFolder.root
        every { context.contentResolver } returns contentResolver
    }

    @Test
    fun `picked file is copied with the extension after the last dot`() {
        givenFile(name = "photo 24.12.2026.jpg", content = "content".byteInputStream())

        val file = FilePickerHelper.createFileFromUri(context, uri)

        assertEquals("content", file?.readText())
        assertTrue(file?.name.orEmpty().matches(Regex("""temp_\d+\.jpg""")))
    }

    @Test
    fun `name without a dot gives a file without an extension`() {
        givenFile(name = null, content = "content".byteInputStream())
        every { uri.lastPathSegment } returns "primary:Download/v1.2/photo"

        val file = FilePickerHelper.createFileFromUri(context, uri)

        assertEquals("content", file?.readText())
        assertEquals("", file?.extension)
    }

    @Test
    fun `failed copy returns null and leaves no file`() {
        // A content provider of another app may fail with any exception
        listOf(IOException(), IllegalStateException()).forEach { exception ->
            val brokenStream = object : InputStream() {
                override fun read(): Int = throw exception
            }
            givenFile(name = "photo.jpg", content = brokenStream)

            assertNull(FilePickerHelper.createFileFromUri(context, uri))
            assertEquals(emptyList<String>(), cacheFolder.root.list()?.toList())
        }
    }

    @Test
    fun `picked file is deleted with the temporary files whatever its name is`() {
        listOf("photo.jpg", "photo", "report.final version", "photo.jpg (1)", "archive.a-b_c").forEach { name ->
            givenFile(name = name, content = "content".byteInputStream())

            val file = FilePickerHelper.createFileFromUri(context, uri)
            assertEquals(true, file?.exists())
            FileHelper.deleteTempFilesFromCache(context)

            assertEquals(false, file?.exists())
        }
    }

    @Test
    fun `file that can not be opened returns null and leaves no file`() {
        givenFile(name = "photo.jpg", content = null)

        assertNull(FilePickerHelper.createFileFromUri(context, uri))
        assertEquals(emptyList<String>(), cacheFolder.root.list()?.toList())
    }

    @Test
    fun `provider that refuses the name returns null`() {
        every { contentResolver.query(uri, null, null, null, null) } throws SecurityException()

        assertNull(FilePickerHelper.createFileFromUri(context, uri))
    }

    private fun givenFile(name: String?, content: InputStream?) {
        val cursor = mockk<Cursor>(relaxUnitFun = true) {
            every { moveToFirst() } returns true
            every { getColumnIndex(any()) } returns 0
            every { getColumnIndexOrThrow(any()) } returns 0
            every { getString(0) } returns name
        }
        every { contentResolver.query(uri, null, null, null, null) } returns cursor
        every { contentResolver.openInputStream(uri) } returns content
    }
}