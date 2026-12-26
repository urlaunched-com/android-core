package com.urlaunched.android.design.ui.expandabletext

import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ExpandableTextTest {
    @get:Rule
    val composeRule = createComposeRule()

    private var text by mutableStateOf("Short")

    @Test
    fun `new text replaces the old one`() {
        setExpandableText()

        text = "Another"

        composeRule.onNodeWithText("Another").assertIsDisplayed()
    }

    @Test
    fun `link expands and collapses the text`() {
        text = "word ".repeat(100).trim()
        setExpandableText()

        clickLink("more")
        composeRule.onNodeWithText("$text less").assertIsDisplayed()

        clickLink("less")
        composeRule.onNodeWithText("... more", substring = true).assertIsDisplayed()
    }

    private fun setExpandableText() {
        composeRule.setContent {
            ExpandableText(
                modifier = Modifier.width(300.dp),
                text = text,
                maxLines = 2,
                textStyle = TextStyle.Default,
                expandTextStyle = TextStyle.Default,
                expandText = "more",
                collapseText = "less",
                expandSuffix = "... "
            )
        }
    }

    private fun clickLink(link: String) {
        val node = composeRule.onNodeWithText(link, substring = true)
        val layouts = mutableListOf<TextLayoutResult>()
        node.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        val layout = layouts.single()
        val linkStart = layout.layoutInput.text.text.lastIndexOf(link)
        node.performTouchInput { click(layout.getBoundingBox(linkStart).center) }
    }
}