package com.urlaunched.android.design.ui.bottomsheet

import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp
import com.composables.core.ModalBottomSheetState
import com.composables.core.SheetDetent
import com.composables.core.rememberModalBottomSheetState

/**
 * A sheet that is released while it stands still goes on to the next height when it is farther than [swipeThreshold]
 * from the one where it was before, or nearer to the next one. How the finger got there does not matter.
 */
@Composable
internal fun rememberSheetState(
    initialDetent: SheetDetent,
    detents: List<SheetDetent>,
    swipeThreshold: () -> Dp
): ModalBottomSheetState {
    lateinit var sheetState: ModalBottomSheetState
    sheetState = rememberModalBottomSheetState(
        initialDetent = initialDetent,
        detents = detents,
        positionalThreshold = { distance ->
            // After a half of the way the library measures from the next height and would send the sheet back. With a
            // half of the distance the nearer height wins, no matter from which one it measures
            if (sheetState.isNearTarget(detents)) maxOf(swipeThreshold(), distance / 2) else swipeThreshold()
        }
    )
    return sheetState
}

/** While nothing is animated, the target is the next height on the way from the one where the sheet was before. */
private fun ModalBottomSheetState.isNearTarget(detents: List<SheetDetent>): Boolean {
    val target = targetDetent
    return detents.all { it == target || progress(from = target, to = it) < 0.5f }
}