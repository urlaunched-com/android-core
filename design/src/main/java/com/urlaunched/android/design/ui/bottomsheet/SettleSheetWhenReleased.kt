package com.urlaunched.android.design.ui.bottomsheet

import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.pointerInput
import com.composables.core.ModalBottomSheetState
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/**
 * Calls [onSettled] when no finger is on the sheet and it stands still. A sheet that stopped between its heights goes
 * back first: a drag has no end for it when the dragged list goes away or the sheet is disabled in the meantime.
 */
internal fun Modifier.settleSheetWhenReleased(sheetState: ModalBottomSheetState, onSettled: () -> Unit): Modifier =
    pointerInput(sheetState) {
        coroutineScope {
            // One event does not always have all the fingers
            val pressedPointers = mutableSetOf<PointerId>()
            var settling: Job? = null

            awaitPointerEventScope {
                while (true) {
                    awaitPointerEvent(PointerEventPass.Initial).changes.forEach { change ->
                        if (change.pressed) pressedPointers += change.id else pressedPointers -= change.id
                    }
                    settling?.cancel()
                    if (pressedPointers.isEmpty()) {
                        settling = launch {
                            sheetState.awaitStandstill()
                            sheetState.settle()
                            onSettled()
                        }
                    }
                }
            }
        }
    }

/** Counts frames and not time: a slow frame of a running animation is not a standstill. */
private suspend fun ModalBottomSheetState.awaitStandstill() {
    var lastOffset = offset
    var stillFrames = 0
    while (stillFrames < STANDSTILL_FRAMES) {
        withFrameNanos {}
        if (offset == lastOffset) stillFrames++ else stillFrames = 0
        lastOffset = offset
    }
}

private suspend fun ModalBottomSheetState.settle() {
    when (progress(from = currentDetent, to = targetDetent)) {
        1f -> animateTo(targetDetent)

        // Stands at its height. An animation that has just been started by the app must not be stopped
        0f -> Unit

        else -> animateTo(currentDetent)
    }
}

private const val STANDSTILL_FRAMES = 5