package com.urlaunched.android.design.ui.textfield

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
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
}