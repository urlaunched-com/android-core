package com.urlaunched.android.design.ui.text

import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.tooling.preview.Preview

/** A part of the text of [ClickableText] that can be tapped: the first place where [substring] occurs. */
data class ClickableLink(val substring: String, val onClick: () -> Unit)

/** A text in which [clickableSubstring] is a link. See the overload for several links. */
@Composable
fun ClickableText(
    fullText: String,
    clickableSubstring: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    clickableStyle: TextStyle = style,
    color: Color = Color.Unspecified,
    clickableColor: Color = MaterialTheme.colorScheme.primary,
    textAlign: TextAlign? = null
) {
    ClickableText(
        fullText = fullText,
        clickableLinks = listOf(ClickableLink(substring = clickableSubstring, onClick = onClick)),
        modifier = modifier,
        style = style,
        clickableStyle = clickableStyle,
        color = color,
        clickableColor = clickableColor,
        textAlign = textAlign
    )
}

/**
 * A text with links that a screen reader announces and opens one by one.
 *
 * A link whose substring is not in [fullText], for example after a change of the translation, stays plain text.
 *
 * ```
 * ClickableText(
 *     fullText = stringResource(R.string.terms_and_privacy),
 *     clickableLinks = listOf(
 *         ClickableLink(substring = stringResource(R.string.terms_part), onClick = onTermsClick),
 *         ClickableLink(substring = stringResource(R.string.privacy_part), onClick = onPrivacyClick)
 *     )
 * )
 * ```
 */
@Composable
fun ClickableText(
    fullText: String,
    clickableLinks: List<ClickableLink>,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    clickableStyle: TextStyle = style,
    color: Color = Color.Unspecified,
    clickableColor: Color = MaterialTheme.colorScheme.primary,
    textAlign: TextAlign? = null
) {
    val text = remember(fullText, clickableLinks, clickableStyle, clickableColor) {
        createLinkedText(
            fullText = fullText,
            links = clickableLinks,
            styles = TextLinkStyles(clickableStyle.toSpanStyle().copy(color = clickableColor))
        )
    }

    Text(
        modifier = modifier,
        text = text,
        style = style,
        color = color,
        textAlign = textAlign
    )
}

private fun createLinkedText(fullText: String, links: List<ClickableLink>, styles: TextLinkStyles): AnnotatedString =
    buildAnnotatedString {
        append(fullText)

        links.forEach { link ->
            val start = fullText.indexOf(link.substring)
            if (start == -1 || link.substring.isEmpty()) return@forEach

            addLink(
                clickable = LinkAnnotation.Clickable(
                    tag = link.substring,
                    styles = styles,
                    linkInteractionListener = { link.onClick() }
                ),
                start = start,
                end = start + link.substring.length
            )
        }
    }

@Preview(showBackground = true)
@Composable
private fun ClickableTextPreview() {
    ClickableText(
        fullText = "By continuing you accept the Terms of Use and the Privacy Policy",
        clickableLinks = listOf(
            ClickableLink(substring = "Terms of Use", onClick = {}),
            ClickableLink(substring = "Privacy Policy", onClick = {})
        ),
        clickableStyle = LocalTextStyle.current.copy(textDecoration = TextDecoration.Underline)
    )
}