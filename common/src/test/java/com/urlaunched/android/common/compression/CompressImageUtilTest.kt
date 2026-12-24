package com.urlaunched.android.common.compression

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import androidx.core.graphics.createBitmap
import androidx.core.graphics.get
import androidx.core.graphics.set
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.io.File

@RunWith(RobolectricTestRunner::class)
class CompressImageUtilTest {
    @Test
    fun `transparent image gets a white background`() {
        val context = RuntimeEnvironment.getApplication()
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
}