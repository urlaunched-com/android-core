package com.urlaunched.android.common.navigation

import android.util.SparseIntArray
import androidx.core.app.FrameMetricsAggregator
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkConstructor
import io.mockk.unmockkAll
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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

    // Up to Android 9 the listener is null when the window was not hardware accelerated
    @Test
    fun `error of the old Android at the end does not leave the screen`() {
        mockkConstructor(FrameMetricsAggregator::class)
        every { anyConstructed<FrameMetricsAggregator>().remove(any()) } throws NullPointerException()

        assertNull(ScreenFrames(mockk()).stop())
    }

    @After
    fun tearDown() = unmockkAll()
}