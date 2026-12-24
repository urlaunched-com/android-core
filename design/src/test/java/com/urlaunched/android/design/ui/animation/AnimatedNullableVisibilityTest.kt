package com.urlaunched.android.design.ui.animation

import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AnimatedNullableVisibilityTest {
    @get:Rule
    val composeRule = createComposeRule()

    private var value by mutableStateOf<String?>(null)

    @Before
    fun setUp() {
        composeRule.setContent {
            AnimatedNullableVisibility(value) { Text(it) }
        }
    }

    @Test
    fun `content follows the value`() {
        composeRule.onNodeWithText("", substring = true).assertDoesNotExist()

        value = "First"
        composeRule.onNodeWithText("First").assertIsDisplayed()

        value = "Second"
        composeRule.onNodeWithText("Second").assertIsDisplayed()
        composeRule.onNodeWithText("First").assertDoesNotExist()
    }

    @Test
    fun `last value stays during the exit animation`() {
        value = "First"
        composeRule.waitForIdle()
        composeRule.mainClock.autoAdvance = false

        value = null
        composeRule.waitForIdle()
        composeRule.mainClock.advanceTimeBy(100)
        composeRule.onNodeWithText("First").assertExists()

        composeRule.mainClock.autoAdvance = true
        composeRule.onNodeWithText("First").assertDoesNotExist()
    }
}