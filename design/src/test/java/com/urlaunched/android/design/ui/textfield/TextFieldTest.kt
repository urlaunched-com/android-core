package com.urlaunched.android.design.ui.textfield

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.maxLength
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import com.urlaunched.android.design.ui.textfield.models.TextFieldsSpacerConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class TextFieldTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `long error wraps and leaves the counter at the end`() {
        composeRule.setContent {
            TextField(modifier = fieldModifier, value = "", error = LONG_TEXT, maxSymbols = 100, onValueChange = {})
        }

        val error = boundsOfText(LONG_TEXT)
        val counter = boundsOfText("0/100")
        assertTrue("counter $counter", counter.width > 20.dp)
        assertTrue("error $error, counter $counter", error.right <= counter.left)
        assertEquals(boundsOfTag(FIELD).right, counter.right)
        assertTrue("error $error is higher than one line of $counter", error.height > counter.height)
    }

    @Test
    fun `counter is at the end without an error`() {
        composeRule.setContent {
            TextField(modifier = fieldModifier, value = "abc", maxSymbols = 100, onValueChange = {})
        }

        assertEquals(boundsOfTag(FIELD).right, boundsOfText("3/100").right)
    }

    @Test
    fun `space for the error is there only with a text below the field`() {
        var error by mutableStateOf<String?>(null)
        var spacer by mutableStateOf(0.dp)
        composeRule.setContent {
            TextField(
                modifier = fieldModifier,
                value = "abc",
                error = error,
                textFieldsSpacerConfig = TextFieldsSpacerConfig(errorSpacer = spacer),
                onValueChange = {}
            )
        }
        val fieldHeight = boundsOfTag(FIELD).height

        spacer = 40.dp
        composeRule.waitForIdle()
        assertEquals(fieldHeight, boundsOfTag(FIELD).height)

        error = "Error"
        composeRule.waitForIdle()
        assertEquals(fieldHeight + 40.dp, boundsOfText("Error").top - boundsOfTag(FIELD).top)

        error = null
        composeRule.waitForIdle()
        assertEquals(fieldHeight, boundsOfTag(FIELD).height)
    }

    @Test
    fun `right to left layout mirrors the field`() {
        composeRule.setContent {
            RightToLeft {
                TextField(
                    modifier = fieldModifier,
                    value = "",
                    placeHolder = "Placeholder",
                    bottomLabel = "Helper",
                    maxSymbols = 100,
                    leadingIcon = { Box(modifier = Modifier.testTag(ICON).size(24.dp)) },
                    onValueChange = {}
                )
            }
        }

        val field = boundsOfTag(FIELD)
        val icon = boundsOfTag(ICON)
        assertEquals(field.right - 16.dp, icon.right)
        assertEquals(icon.left - 8.dp, boundsOfText("Placeholder").right)
        assertEquals(field.right, boundsOfText("Helper").right)
        assertEquals(field.left, boundsOfText("0/100").left)
    }

    @Test
    fun `input text alignment applies to the whole height of the field`() {
        composeRule.setContent {
            TextField(
                modifier = fieldModifier,
                value = "",
                placeHolder = "Placeholder",
                textFieldHeight = 200.dp,
                inputTextAlignment = Alignment.Bottom,
                onValueChange = {}
            )
        }

        assertEquals(boundsOfTag(FIELD).top + 200.dp - 16.dp, boundsOfText("Placeholder").bottom)
    }

    @Test
    fun `bottom end icon lies in the corner and leaves the text in place`() {
        composeRule.setContent {
            TextField(
                modifier = fieldModifier,
                value = "",
                placeHolder = "Placeholder",
                textFieldHeight = 200.dp,
                inputTextAlignment = Alignment.Top,
                bottomEndIcon = { Box(modifier = Modifier.testTag(ICON).size(24.dp)) },
                onValueChange = {}
            )
        }

        val field = boundsOfTag(FIELD)
        val icon = boundsOfTag(ICON)
        assertEquals(24.dp, icon.width)
        assertEquals(field.right, icon.right)
        assertEquals(field.top + 200.dp, icon.bottom)
        assertEquals(field.top + 16.dp, boundsOfText("Placeholder").top)
    }

    @Test
    fun `field with a state has the same layout as the field with a value`() {
        val state = TextFieldState()
        composeRule.setContent {
            Column {
                TextField(
                    modifier = fieldModifier,
                    value = "",
                    placeHolder = "Placeholder",
                    bottomLabel = "Helper",
                    maxSymbols = 10,
                    onValueChange = {}
                )
                TextField(
                    modifier = Modifier.testTag(STATE_FIELD).width(300.dp),
                    state = state,
                    placeHolder = "State placeholder",
                    bottomLabel = "State helper",
                    maxSymbols = 20
                )
            }
        }

        val top = boundsOfTag(STATE_FIELD).top
        assertEquals(boundsOfTag(FIELD).height, boundsOfTag(STATE_FIELD).height)
        assertEquals(boundsOfText("Placeholder").top, boundsOfText("State placeholder").top - top)
        assertEquals(boundsOfText("Helper").top, boundsOfText("State helper").top - top)
        assertEquals(300.dp, boundsOfText("0/20").right)
    }

    @Test
    fun `input into the field with a state changes the state and the counter`() {
        val state = TextFieldState()
        composeRule.setContent {
            TextField(
                modifier = fieldModifier,
                state = state,
                placeHolder = "Placeholder",
                maxSymbols = 10,
                inputTransformation = InputTransformation.maxLength(3)
            )
        }

        composeRule.onNodeWithTag(FIELD).performTextInput("abc")
        composeRule.onNodeWithTag(FIELD).performTextInput("d")

        assertEquals("abc", state.text.toString())
        composeRule.onNodeWithText("3/10", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithText("Placeholder", useUnmergedTree = true).assertDoesNotExist()
    }

    private fun boundsOfText(text: String): DpRect =
        composeRule.onNodeWithText(text, useUnmergedTree = true).getUnclippedBoundsInRoot()

    private fun boundsOfTag(tag: String): DpRect =
        composeRule.onNodeWithTag(tag, useUnmergedTree = true).getUnclippedBoundsInRoot()

    @Composable
    private fun RightToLeft(content: @Composable () -> Unit) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl, content = content)
    }

    private companion object {
        const val FIELD = "field"
        const val STATE_FIELD = "state field"
        const val ICON = "icon"
        const val LONG_TEXT = "The message of the server that is long enough to take more than one line of the field"

        val fieldModifier = Modifier.testTag(FIELD).width(300.dp)
    }
}