package com.urlaunched.android.common.compression

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.core.graphics.createBitmap
import androidx.core.graphics.get
import androidx.core.graphics.set
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowNativeBitmap
import java.io.File
import java.io.OutputStream

@RunWith(RobolectricTestRunner::class)
class CompressImageUtilTest {
    private val context = RuntimeEnvironment.getApplication()
    private val outDir = File(context.cacheDir, "compressed")

    @Test
    @Config(shadows = [ShadowCutBitmap::class])
    fun `image that is cut during the compression is not returned`() {
        // The smallest format, 8 x 8 px in black and white, because the test can not compress a picture of its own
        val image = File(context.cacheDir, "image.wbmp").apply { writeBytes(byteArrayOf(0, 0, 8, 8) + ByteArray(8)) }

        assertNull(CompressImageUtil.compressImage(image, context, outDir))
        assertNoFileIsLeft()
    }

    @Test
    fun `image is made smaller until it fits`() {
        val image = createImage(width = 400, height = 200)

        val result = CompressImageUtil.compressImage(
            input = image,
            context = context,
            outDir = outDir,
            targetSize = image.length() * 2 / 3,
            minWidth = 40,
            minHeight = 20
        )

        assertEquals(listOf(result), outDir.listFiles()?.toList())
        val bytes = result!!.readBytes()
        assertTrue("${bytes.size} bytes", bytes.size <= image.length() * 2 / 3)
        assertEquals(JPEG_END, bytes.takeLast(JPEG_END.size))
        val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        assertTrue("width ${bitmap.width}", bitmap.width in 40..<400)
    }

    @Test
    fun `image that would become too small leaves no file`() {
        val image = createImage(width = 40, height = 20)

        assertNull(CompressImageUtil.compressImage(image, context, outDir, targetSize = 1))
        assertNoFileIsLeft()
    }

    @Test
    fun `exception leaves no file`() {
        val image = createImage(width = 2, height = 2)

        // Without a minimum it is scaled down to nothing
        assertThrows(IllegalArgumentException::class.java) {
            CompressImageUtil.compressImage(image, context, outDir, targetSize = 1, minWidth = 0, minHeight = 0)
        }
        assertNoFileIsLeft()
    }

    @Test
    fun `transparent image gets a white background`() {
        val image = File(context.cacheDir, "image.png")
        val bitmap = createBitmap(40, 20).apply { this[0, 0] = Color.BLUE }
        image.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }

        val result = BitmapFactory.decodeFile(CompressImageUtil.compressImage(image, context)?.path)

        assertEquals(Color.WHITE, result[30, 10])
        assertNotEquals(Color.WHITE, result[0, 0])
    }

    @Test
    fun `image is decoded in full size until a half of it is enough`() {
        assertEquals(1, sampleSize(width = 4_000, height = 3_000))
        assertEquals(1, sampleSize(width = 8_000, height = 4_999))
        assertEquals(2, sampleSize(width = 8_000, height = 5_000))
        assertEquals(2, sampleSize(width = 12_000, height = 9_000))
        assertEquals(4, sampleSize(width = 16_320, height = 12_240))
    }

    @Test
    fun `unknown size is not divided`() {
        assertEquals(1, sampleSize(width = -1, height = -1))
        assertEquals(1, sampleSize(width = 0, height = 0, targetSize = 0, minPixels = 0))
    }

    @Test
    fun `image is not divided when its size is not limited`() {
        assertEquals(1, sampleSize(width = 12_000, height = 9_000, targetSize = Long.MAX_VALUE))
    }

    @Test
    fun `at least the minimum size is left`() {
        assertEquals(4, sampleSize(width = 8_000, height = 6_000, targetSize = 1_000, minPixels = 2_000_000))
        assertEquals(2, sampleSize(width = 8_000, height = 6_000, targetSize = 1_000, minPixels = 3_000_001))
    }

    private fun sampleSize(width: Int, height: Int, targetSize: Long = 5_000_000, minPixels: Long = 1920 * 1080) =
        CompressImageUtil.calculateSampleSize(
            width = width,
            height = height,
            targetSize = targetSize,
            minPixels = minPixels
        )

    private fun assertNoFileIsLeft() = assertEquals(emptyList<File>(), outDir.listFiles()?.toList())

    /** A JPEG with one color in each quarter. */
    private fun createImage(width: Int, height: Int): File {
        val bitmap = createBitmap(width, height)
        val canvas = Canvas(bitmap)
        val paint = Paint()
        CORNER_COLORS.forEachIndexed { index, color ->
            paint.color = color
            val left = index % 2 * width / 2f
            val top = index / 2 * height / 2f
            canvas.drawRect(left, top, left + width / 2f, top + height / 2f, paint)
        }

        return File(context.cacheDir, "image.jpg").apply {
            outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 100, it) }
        }
    }

    /** Android answers like this when there is no memory or no space for the rest: a part is written, no exception. */
    @Implements(Bitmap::class)
    class ShadowCutBitmap : ShadowNativeBitmap() {
        @Implementation
        @Suppress("UnusedParameter")
        fun compress(format: Bitmap.CompressFormat, quality: Int, stream: OutputStream): Boolean {
            stream.write(ByteArray(10))
            return false
        }
    }

    private companion object {
        val CORNER_COLORS = listOf(Color.RED, Color.GREEN, Color.BLUE, Color.YELLOW)
        val JPEG_END = listOf(0xFF.toByte(), 0xD9.toByte())
    }
}