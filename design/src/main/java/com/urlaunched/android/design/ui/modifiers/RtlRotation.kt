package com.urlaunched.android.design.ui.modifiers

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection

/**
 * Turns the content by 180 degrees in a right-to-left layout, so that an arrow points the other way. The top and the
 * bottom change places too: an icon that is not symmetric needs `android:autoMirrored` in its drawable instead.
 */
@Composable
fun Modifier.rtlRotation(): Modifier = if (LocalLayoutDirection.current == LayoutDirection.Rtl) rotate(180f) else this