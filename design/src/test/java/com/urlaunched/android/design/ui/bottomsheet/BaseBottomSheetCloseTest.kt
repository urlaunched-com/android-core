package com.urlaunched.android.design.ui.bottomsheet

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class BaseBottomSheetCloseTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `sheet closes whenever the app closes it after a tap`() {
        var isShow by mutableStateOf(true)
        composeRule.setContent {
            BaseBottomSheet(isShow = isShow, onDismiss = {}) {
                Box(Modifier.testTag("content").fillMaxWidth().height(400.dp))
            }
        }
        composeRule.mainClock.advanceTimeBy(2_000)
        val stayedOpen = mutableListOf<Int>()

        (0..14).forEach { frames ->
            composeRule.mainClock.autoAdvance = false
            composeRule.onNodeWithTag("content").performTouchInput { click() }
            repeat(frames) { composeRule.mainClock.advanceTimeByFrame() }
            isShow = false
            repeat(200) { composeRule.mainClock.advanceTimeByFrame() }
            composeRule.mainClock.autoAdvance = true
            composeRule.waitForIdle()
            if (composeRule.onAllNodesWithTag("content").fetchSemanticsNodes().isNotEmpty()) stayedOpen += frames
            // Open again for the next delay
            isShow = true
            composeRule.waitForIdle()
            composeRule.mainClock.advanceTimeBy(2_000)
            composeRule.waitForIdle()
        }

        assertEquals("frames after the touch at which the sheet stays open", emptyList<Int>(), stayedOpen)
    }

    @Test
    fun `sheet closes whenever the app closes it after a cancelled drag`() {
        var isShow by mutableStateOf(true)
        composeRule.setContent {
            BaseBottomSheet(isShow = isShow, onDismiss = {}) {
                Box(Modifier.testTag("content").fillMaxWidth().height(400.dp))
            }
        }
        composeRule.mainClock.advanceTimeBy(2_000)
        val stayedOpen = mutableListOf<Int>()

        (0..14).forEach { frames ->
            composeRule.mainClock.autoAdvance = false
            composeRule.onNodeWithTag("content").performTouchInput { down(Offset(200f, 100f)) }
            repeat(5) {
                composeRule.onNodeWithTag("content").performTouchInput { moveBy(Offset(0f, 7f)) }
                composeRule.mainClock.advanceTimeByFrame()
            }
            composeRule.onNodeWithTag("content").performTouchInput { cancel() }
            repeat(frames) { composeRule.mainClock.advanceTimeByFrame() }
            isShow = false
            repeat(200) { composeRule.mainClock.advanceTimeByFrame() }
            composeRule.mainClock.autoAdvance = true
            composeRule.waitForIdle()
            if (composeRule.onAllNodesWithTag("content").fetchSemanticsNodes().isNotEmpty()) stayedOpen += frames
            // Open again for the next delay
            isShow = true
            composeRule.waitForIdle()
            composeRule.mainClock.advanceTimeBy(2_000)
            composeRule.waitForIdle()
        }

        assertEquals("frames after the touch at which the sheet stays open", emptyList<Int>(), stayedOpen)
    }
}