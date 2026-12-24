package com.urlaunched.android.common.navigation

import android.util.SparseIntArray
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Test

class ScreenFramesTest {
    @Test
    fun `frames are counted by their duration`() {
        val durations = listOf(8 to 100, 16 to 20, 17 to 5, 700 to 2, 701 to 1)
        val array = mockk<SparseIntArray>()
        every { array.size() } returns durations.size
        every { array.keyAt(any()) } answers { durations[firstArg()].first }
        every { array.valueAt(any()) } answers { durations[firstArg()].second }

        assertEquals(FrameCounts(total = 128, slow = 8, frozen = 1), array.toFrameCounts())
    }
}