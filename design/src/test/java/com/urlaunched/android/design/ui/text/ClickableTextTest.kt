package com.urlaunched.android.design.ui.text

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextDecoration
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ClickableTextTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val clicks = mutableListOf<String>()

    @Test
    fun `each link calls its own action and the rest of the text none`() {
        setText("Accept the terms and the policy", "terms", "policy")

        click("terms")
        click("policy")
        click("Accept")

        assertEquals(listOf("terms", "policy"), clicks)
    }

    @Test
    fun `missing or empty substring leaves the text without this link`() {
        setText("Accept the terms", "conditions", "", "terms")

        composeRule.onNodeWithText("Accept the terms").assertIsDisplayed()
        assertEquals(listOf("terms"), text().linkTexts())
    }

    @Test
    fun `link of a text that is one substring takes the whole text`() {
        composeRule.setContent {
            ClickableText(
                fullText = "Open settings",
                clickableSubstring = "Open settings",
                onClick = { clicks += "all" }
            )
        }

        assertEquals(listOf("Open settings"), text().linkTexts())
        click("settings")
        assertEquals(listOf("all"), clicks)
    }

    @Test
    fun `link has its own style and color`() {
        setText("Accept the terms", "terms")

        val style = (text().links().single().item as LinkAnnotation.Clickable).styles?.style
        assertEquals(Color.Red, style?.color)
        assertEquals(TextDecoration.Underline, style?.textDecoration)
    }

    private fun setText(fullText: String, vararg substrings: String) {
        composeRule.setContent { LinkedText(fullText, substrings.toList()) }
    }

    @Composable
    private fun LinkedText(fullText: String, substrings: List<String>) {
        ClickableText(
            fullText = fullText,
            clickableLinks = substrings.map { ClickableLink(substring = it, onClick = { clicks += it }) },
            clickableStyle = TextStyle(textDecoration = TextDecoration.Underline),
            clickableColor = Color.Red
        )
    }

    private fun click(word: String) {
        val bounds = layout().getBoundingBox(text().indexOf(word))
        textNode().performTouchInput { click(bounds.center) }
        composeRule.waitForIdle()
    }

    private fun text() = layout().layoutInput.text

    private fun AnnotatedString.links() = getLinkAnnotations(0, length)

    private fun AnnotatedString.linkTexts() = links().map { substring(it.start, it.end) }

    private fun layout(): TextLayoutResult {
        val layouts = mutableListOf<TextLayoutResult>()
        textNode().performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        return layouts.single()
    }

    private fun textNode() = composeRule.onNodeWithText("", substring = true)
}