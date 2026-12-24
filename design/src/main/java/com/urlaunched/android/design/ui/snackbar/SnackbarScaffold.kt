package com.urlaunched.android.design.ui.snackbar

import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.offset
import androidx.compose.material3.FabPosition
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarData
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.contentColorFor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/**
 * A [Scaffold] that owns the [SnackbarHostState] and hands it to its [content], so that every screen inside shows its
 * messages in the same snackbar.
 *
 * ```
 * SnackbarScaffold(
 *     snackbar = { data -> AppSnackbar(text = data.visuals.message, onClose = data::dismiss) }
 * ) { padding, snackbarHostState ->
 *     AppNavHost(modifier = Modifier.padding(padding), snackbarHostState = snackbarHostState)
 * }
 * ```
 *
 * @param dismissOnSwipeDown lets the user close the snackbar with a swipe down
 * @param snackbar the look of the snackbar. `Modifier.imePadding()` on it keeps it above the keyboard.
 */
@Composable
fun SnackbarScaffold(
    modifier: Modifier = Modifier,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    topBar: @Composable () -> Unit = {},
    bottomBar: @Composable () -> Unit = {},
    floatingActionButton: @Composable () -> Unit = {},
    floatingActionButtonPosition: FabPosition = FabPosition.End,
    containerColor: Color = MaterialTheme.colorScheme.background,
    contentColor: Color = contentColorFor(containerColor),
    contentWindowInsets: WindowInsets = ScaffoldDefaults.contentWindowInsets,
    dismissOnSwipeDown: Boolean = false,
    snackbar: @Composable (snackbarData: SnackbarData) -> Unit = { snackbarData -> Snackbar(snackbarData) },
    content: @Composable (paddingValues: PaddingValues, snackbarHostState: SnackbarHostState) -> Unit
) {
    Scaffold(
        modifier = modifier,
        topBar = topBar,
        bottomBar = bottomBar,
        floatingActionButton = floatingActionButton,
        floatingActionButtonPosition = floatingActionButtonPosition,
        containerColor = containerColor,
        contentColor = contentColor,
        contentWindowInsets = contentWindowInsets,
        snackbarHost = {
            SnackbarHost(hostState = snackbarHostState) { snackbarData ->
                Box(modifier = if (dismissOnSwipeDown) Modifier.swipeDown(snackbarData::dismiss) else Modifier) {
                    snackbar(snackbarData)
                }
            }
        },
        content = { paddingValues -> content(paddingValues, snackbarHostState) }
    )
}

@Composable
private fun Modifier.swipeDown(onSwipe: () -> Unit): Modifier {
    var offset by remember { mutableFloatStateOf(0f) }
    val swipeDistance = with(LocalDensity.current) { SWIPE_DISTANCE.toPx() }

    return offset { IntOffset(x = 0, y = offset.roundToInt()) }
        .draggable(
            state = rememberDraggableState { delta -> offset = (offset + delta).coerceAtLeast(0f) },
            orientation = Orientation.Vertical,
            onDragStopped = { if (offset > swipeDistance) onSwipe() else offset = 0f }
        )
}

private val SWIPE_DISTANCE = 24.dp

@Preview(showBackground = true)
@Composable
private fun SnackbarScaffoldPreview() {
    SnackbarScaffold { _, snackbarHostState ->
        LaunchedEffect(Unit) { snackbarHostState.showSnackbar("Message") }
    }
}