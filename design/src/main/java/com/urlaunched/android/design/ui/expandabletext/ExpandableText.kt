package com.urlaunched.android.design.ui.expandabletext

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withLink

@Composable
fun ExpandableText(
    modifier: Modifier = Modifier,
    text: String,
    maxLines: Int,
    textStyle: TextStyle,
    expandTextStyle: TextStyle,
    expandText: String,
    collapseText: String,
    expandSuffix: String
) {
    var isExpanded by remember { mutableStateOf(value = false) }
    var adjustedText by remember(text) { mutableStateOf(value = text) }
    var showOverflow by remember(text) { mutableStateOf(value = false) }

    val linkStyles = TextLinkStyles(style = expandTextStyle.toSpanStyle())
    val annotatedText = buildAnnotatedString {
        if (isExpanded) {
            append(text)
            append(SPACE)
            withLink(LinkAnnotation.Clickable(tag = READ_LESS_TAG, styles = linkStyles) { isExpanded = false }) {
                append(collapseText)
            }
        } else {
            append(adjustedText)

            if (showOverflow) {
                append(expandSuffix)
                withLink(LinkAnnotation.Clickable(tag = READ_MORE_TAG, styles = linkStyles) { isExpanded = true }) {
                    append(expandText)
                }
            }
        }
    }

    Box(modifier = modifier) {
        BasicText(
            text = annotatedText,
            style = textStyle,
            maxLines = if (isExpanded) Int.MAX_VALUE else maxLines,
            onTextLayout = { layoutResult ->
                if (!isExpanded && layoutResult.hasVisualOverflow) {
                    showOverflow = true
                    val lastCharIndex = layoutResult.getLineEnd(lineIndex = maxLines - 1)
                    adjustedText = text
                        .substring(startIndex = 0, endIndex = lastCharIndex)
                        .dropLast(expandText.length)
                        .dropLastWhile { it == SPACE_CHAR || it == DOT_CHAR }
                }
            }
        )
    }
}

private const val SPACE = " "
private const val SPACE_CHAR = ' '
private const val DOT_CHAR = '.'

private const val READ_MORE_TAG = "read_more_tag"
private const val READ_LESS_TAG = "read_less_tag"