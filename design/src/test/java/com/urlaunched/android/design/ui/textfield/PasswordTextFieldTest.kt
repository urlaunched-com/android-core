package com.urlaunched.android.design.ui.textfield

import android.text.InputType
import android.view.View
import android.view.inputmethod.EditorInfo
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import com.urlaunched.android.design.ui.textfield.models.TextFieldTopLabelConfig
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PasswordTextFieldTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `style of the app applies to the password field`() {
        composeRule.setContent {
            CompositionLocalProvider(
                LocalTextFieldTopLabelConfig provides TextFieldTopLabelConfig(focusedColor = Color.Green)
            ) {
                PasswordTextField(
                    value = "secret",
                    label = "Password",
                    onValueChange = {},
                    passwordVisibleIcon = {},
                    passwordHiddenIcon = {}
                )
            }
        }

        val layouts = mutableListOf<TextLayoutResult>()
        composeRule.onNodeWithText("Password", useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        assertEquals(Color.Green, layouts.single().layoutInput.style.color)
    }

    @Test
    fun `keyboard does not learn the password when only the action is changed`() {
        assertEquals(
            InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD,
            keyboardInputType(KeyboardOptions(imeAction = ImeAction.Done))
        )
    }

    @Test
    fun `password can have another keyboard type`() {
        assertEquals(
            InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD,
            keyboardInputType(KeyboardOptions(keyboardType = KeyboardType.NumberPassword))
        )
    }

    @Test
    fun `other options of the app stay`() {
        val editorInfo = keyboardEditorInfo(
            KeyboardOptions(
                capitalization = KeyboardCapitalization.Words,
                keyboardType = KeyboardType.Text,
                imeAction = ImeAction.Send
            )
        )

        assertEquals(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS, editorInfo.inputType)
        assertEquals(EditorInfo.IME_ACTION_SEND, editorInfo.imeOptions and EditorInfo.IME_MASK_ACTION)
    }

    private fun keyboardInputType(keyboardOptions: KeyboardOptions): Int = keyboardEditorInfo(keyboardOptions).inputType

    private fun keyboardEditorInfo(keyboardOptions: KeyboardOptions): EditorInfo {
        lateinit var view: View
        composeRule.setContent {
            view = LocalView.current
            PasswordTextField(
                value = "",
                keyboardOptions = keyboardOptions,
                onValueChange = {},
                passwordVisibleIcon = {},
                passwordHiddenIcon = {}
            )
        }
        composeRule.onNode(hasSetTextAction()).performClick()

        return composeRule.runOnIdle {
            EditorInfo().also { view.onCreateInputConnection(it) }
        }
    }
}