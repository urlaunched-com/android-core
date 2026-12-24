package com.urlaunched.android.design.ui.image

import androidx.compose.ui.unit.IntSize
import org.junit.Assert.assertEquals
import org.junit.Test

class CdnImageSizeTest {
    private val maxSize = IntSize(width = 4096, height = 4096)

    @Test
    fun `size within the limit is only scaled`() {
        val size = IntSize(width = 1600, height = 1001).toCdnImageSize(scaleFactor = 0.5f, maxSize = maxSize)

        assertEquals(IntSize(width = 800, height = 501), size)
    }

    @Test
    fun `size over the limit gets smaller with the same ratio`() {
        val size = IntSize(width = 3000, height = 6000).toCdnImageSize(scaleFactor = 2f, maxSize = maxSize)

        assertEquals(IntSize(width = 2048, height = 4096), size)
    }

    @Test
    fun `short side of a very long image stays`() {
        val size = IntSize(width = 100_000, height = 10).toCdnImageSize(scaleFactor = 1f, maxSize = maxSize)

        assertEquals(IntSize(width = 4096, height = 1), size)
    }
}