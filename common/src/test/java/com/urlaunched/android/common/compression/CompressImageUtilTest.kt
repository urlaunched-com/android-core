package com.urlaunched.android.common.compression

import org.junit.Assert.assertEquals
import org.junit.Test

class CompressImageUtilTest {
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
        assertEquals(1, CompressImageUtil.calculateSampleSize(width = 0, height = 0, minPixels = 0))
    }

    private fun sampleSize(width: Int, height: Int) =
        CompressImageUtil.calculateSampleSize(width = width, height = height, minPixels = 10_000_000)
}