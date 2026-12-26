package com.urlaunched.android.design.ui.bottomsheet

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified
import com.composables.core.ModalBottomSheet
import com.composables.core.Scrim
import com.composables.core.Sheet
import com.composables.core.SheetDetent
import com.urlaunched.android.design.resources.dimens.Dimens

/**
 * @param swipeToDismissFraction up to 0.5. A sheet that is dragged down by a larger part of its height and released
 * while it stands still is dismissed, after a shorter drag it goes back. Only the place of the release counts, also
 * after a drag back up. A release while the finger moves dismisses or opens the sheet in the direction of the finger
 * @param allowSwipeToDismiss false turns every drag of the sheet off, a tap outside and the back button still dismiss it
 * @param topDragAreaHeight only a drag that starts within this height from the top of the sheet moves it, for a sheet with
 * a list, a map or a zoomable image. By default the whole sheet does
 * @param contentPadding padding between the background of the sheet and [content]
 * @param contentWindowInsets system insets that [content] is kept out of, the background goes under them. It is read
 * inside the window of the sheet, so `{ WindowInsets.ime }` works too. A sheet usually needs only the navigation bar
 * and the keyboard, `{ WindowInsets.navigationBars.union(WindowInsets.ime) }`. `safeDrawing` also leaves a strip for
 * the status bar above the content
 * @param topFloatingContent is shown above the sheet, without its background, and moves together with it
 */
@Composable
fun BaseBottomSheet(
    modifier: Modifier = Modifier,
    isShow: Boolean,
    onDismiss: () -> Unit,
    skipPartiallyExpanded: Boolean = true,
    swipeToDismissFraction: Float = 0.2f,
    background: Color = Color.White,
    shape: RoundedCornerShape =
        RoundedCornerShape(topStart = Dimens.cornerRadiusNormal, topEnd = Dimens.cornerRadiusNormal),
    partiallyExpandedFraction: Float = 0.6f,
    allowSwipeToDismiss: Boolean = true,
    topDragAreaHeight: Dp = Dp.Unspecified,
    contentPadding: PaddingValues = PaddingValues(),
    contentWindowInsets: @Composable () -> WindowInsets = { WindowInsets(0, 0, 0, 0) },
    topFloatingContent: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit
) {
    var contentHeight by remember { mutableStateOf(Dimens.zeroDp) }
    var isTopAreaDragged by remember { mutableStateOf(false) }
    val isDraggedByTopAreaOnly = allowSwipeToDismiss && topDragAreaHeight.isSpecified

    val partiallyExpanded = SheetDetent(identifier = PARTIALLY_EXPANDED_ID) { containerHeight, _ ->
        containerHeight * partiallyExpandedFraction
    }

    val density = LocalDensity.current

    val sheetState = rememberSheetState(
        initialDetent = if (LocalInspectionMode.current && isShow) SheetDetent.FullyExpanded else SheetDetent.Hidden,
        detents = if (skipPartiallyExpanded) {
            listOf(SheetDetent.Hidden, SheetDetent.FullyExpanded)
        } else {
            listOf(SheetDetent.Hidden, partiallyExpanded, SheetDetent.FullyExpanded)
        },
        swipeThreshold = { contentHeight * swipeToDismissFraction }
    )

    ModalBottomSheet(
        state = sheetState,
        onDismiss = onDismiss
    ) {
        Scrim()

        val surfaceModifier = Modifier
            .clip(shape)
            .background(background)
        val heightModifier = Modifier
            .onSizeChanged { contentHeight = (it.height / density.density).dp }
            .settleSheetWhenReleased(sheetState) { isTopAreaDragged = false }
        val contentModifier = Modifier
            .then(
                if (isDraggedByTopAreaOnly) {
                    Modifier.sheetTopDragArea(
                        height = topDragAreaHeight,
                        onSheetEnabledChange = { isTopAreaDragged = it }
                    )
                } else {
                    Modifier
                }
            )
            .windowInsetsPadding(contentWindowInsets())
            .padding(contentPadding)

        Sheet(
            modifier = modifier
                .fillMaxWidth()
                .then(if (topFloatingContent == null) surfaceModifier else Modifier),
            enabled = if (isDraggedByTopAreaOnly) isTopAreaDragged else allowSwipeToDismiss
        ) {
            // One layout for both cases, the content keeps its state when the floating content comes or goes
            Column(
                modifier = heightModifier,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (topFloatingContent != null) {
                    // The sheet covers the scrim here and takes the taps from it
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .pointerInput(sheetState) {
                                detectTapGestures { sheetState.targetDetent = SheetDetent.Hidden }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Box(modifier = Modifier.pointerInput(Unit) { detectTapGestures {} }) {
                            topFloatingContent()
                        }
                    }
                }

                Box(
                    modifier = if (topFloatingContent == null) {
                        contentModifier
                    } else {
                        Modifier
                            .weight(weight = 1f, fill = false)
                            .fillMaxWidth()
                            .then(surfaceModifier)
                            .then(contentModifier)
                    }
                ) {
                    content()
                }
            }
        }
    }

    LaunchedEffect(isShow) {
        sheetState.targetDetent = if (isShow) {
            SheetDetent.FullyExpanded
        } else {
            SheetDetent.Hidden
        }
    }
}

private const val PARTIALLY_EXPANDED_ID = "partiallyExpanded"