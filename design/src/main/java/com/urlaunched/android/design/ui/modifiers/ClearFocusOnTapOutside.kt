package com.urlaunched.android.design.ui.modifiers

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager

/**
 * Takes the focus from a text field, which hides the keyboard, when the user taps a place of this container where
 * nothing else handles the tap. Meant for the root of a screen with text fields.
 */
@Composable
fun Modifier.clearFocusOnTapOutside(focusManager: FocusManager = LocalFocusManager.current): Modifier =
    pointerInput(focusManager) {
        detectTapGestures(onTap = { focusManager.clearFocus() })
    }