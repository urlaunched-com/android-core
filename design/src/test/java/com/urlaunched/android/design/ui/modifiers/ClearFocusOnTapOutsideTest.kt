package com.urlaunched.android.design.ui.modifiers

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ClearFocusOnTapOutsideTest {
    @get:Rule
    val composeRule = createComposeRule()

    private var isButtonClicked = false

    @Before
    fun setUp() {
        composeRule.setContent {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("screen")
                    .clearFocusOnTapOutside()
                    .verticalScroll(rememberScrollState())
            ) {
                BasicTextField(value = "Text", onValueChange = {})
                Button(onClick = { isButtonClicked = true }) { Text("Button") }
                Spacer(modifier = Modifier.height(2000.dp))
            }
        }
        composeRule.onNodeWithText("Text").performClick()
    }

    @Test
    fun `tap beside the field takes its focus`() {
        composeRule.onNodeWithText("Text").assertIsFocused()

        composeRule.onNodeWithTag("screen").performTouchInput { click(bottomRight) }

        composeRule.onNodeWithText("Text").assertIsNotFocused()
    }

    @Test
    fun `field keeps the focus while the user scrolls`() {
        composeRule.onNodeWithTag("screen").performTouchInput { swipe(start = bottomRight, end = centerRight) }

        composeRule.onNodeWithText("Text").assertIsFocused()
    }

    @Test
    fun `tap on a button stays with the button`() {
        composeRule.onNodeWithText("Button").performClick()

        assertTrue(isButtonClicked)
        composeRule.onNodeWithText("Text").assertIsFocused()
    }
}