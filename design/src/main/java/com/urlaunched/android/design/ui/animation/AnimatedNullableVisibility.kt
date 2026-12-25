package com.urlaunched.android.design.ui.animation

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.node.Ref

/**
 * An [AnimatedVisibility] that shows [content] while [value] is not null. During the exit animation the content keeps
 * the last value, so it does not disappear at once.
 */
@Composable
fun <T : Any> AnimatedNullableVisibility(
    value: T?,
    modifier: Modifier = Modifier,
    enter: EnterTransition = fadeIn() + expandVertically(),
    exit: ExitTransition = fadeOut() + shrinkVertically(),
    content: @Composable AnimatedVisibilityScope.(value: T) -> Unit
) {
    val lastValue = remember { Ref<T>() }
    if (value != null) {
        lastValue.value = value
    }

    AnimatedVisibility(
        modifier = modifier,
        visible = value != null,
        enter = enter,
        exit = exit
    ) {
        lastValue.value?.let { content(it) }
    }
}