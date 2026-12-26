package com.urlaunched.android.design.ui.bottomsheet

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitVerticalTouchSlopOrCancellation
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollDispatcher
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScrollModifierNode
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.SuspendingPointerInputModifierNode
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.node.DelegatingNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch

/**
 * Drags the sheet by the top [height] of the element and leaves the gestures that start below it to the content: an
 * embedded view loses its gesture as soon as one event of it is consumed.
 *
 * An enabled sheet drags by its whole surface and follows the nested scroll of its content. So it has to be enabled only
 * for a gesture in the top area, which moves the sheet as a nested scroll: from [onSheetEnabledChange] with `true` until
 * the sheet stands still again, see [settleSheetWhenReleased].
 */
internal fun Modifier.sheetTopDragArea(height: Dp, onSheetEnabledChange: (isEnabled: Boolean) -> Unit): Modifier =
    this then SheetTopDragAreaElement(height, onSheetEnabledChange)

private data class SheetTopDragAreaElement(
    private val height: Dp,
    private val onSheetEnabledChange: (isEnabled: Boolean) -> Unit
) : ModifierNodeElement<SheetTopDragAreaNode>() {
    override fun create() = SheetTopDragAreaNode(height, onSheetEnabledChange)

    override fun update(node: SheetTopDragAreaNode) {
        node.height = height
        node.onSheetEnabledChange = onSheetEnabledChange
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "sheetTopDragArea"
        properties["height"] = height
    }
}

private class SheetTopDragAreaNode(var height: Dp, var onSheetEnabledChange: (isEnabled: Boolean) -> Unit) :
    DelegatingNode(),
    NestedScrollConnection {
    private val nestedScrollDispatcher = NestedScrollDispatcher()

    init {
        delegate(nestedScrollModifierNode(connection = this, dispatcher = nestedScrollDispatcher))
        delegate(SuspendingPointerInputModifierNode { awaitEachGesture { handleGesture() } })
    }

    private suspend fun AwaitPointerEventScope.handleGesture() {
        val down = awaitFirstDown(requireUnconsumed = false)
        val isInTopArea = down.position.y <= height.toPx()
        onSheetEnabledChange(isInTopArea)
        if (isInTopArea) dragSheet(down.id)
    }

    private suspend fun AwaitPointerEventScope.dragSheet(pointerId: PointerId) {
        val velocityTracker = VelocityTracker()
        var position = Offset.Zero
        var lastDragMillis = 0L

        fun drag(change: PointerInputChange, y: Float) {
            val delta = Offset(x = 0f, y = y)
            change.consume()
            // The element moves together with the finger, its own coordinates would give no velocity
            position += delta
            velocityTracker.addPosition(change.uptimeMillis, position)
            lastDragMillis = change.uptimeMillis

            val consumed = nestedScrollDispatcher.dispatchPreScroll(delta, NestedScrollSource.UserInput)
            nestedScrollDispatcher.dispatchPostScroll(consumed, delta - consumed, NestedScrollSource.UserInput)
        }

        awaitVerticalTouchSlopOrCancellation(pointerId) { change, overSlop -> drag(change, overSlop) } ?: return

        while (true) {
            // The enabled sheet would drag by a second finger too
            val (changes, otherChanges) = awaitPointerEvent().changes.partition { it.id == pointerId }
            otherChanges.forEach { it.consume() }
            // The enabled sheet is a new parent for the second finger, so the events of that finger come on their own
            val change = changes.firstOrNull() ?: continue
            when {
                // Cancelled: the sheet goes back without a fling
                change.isConsumed -> return

                change.changedToUp() -> {
                    // A finger that stands still sends no events, the tracker knows only the moves before the pause
                    val pauseMillis = change.uptimeMillis - lastDragMillis
                    if (pauseMillis > POINTER_STOPPED_MILLIS) velocityTracker.resetTracking()
                    settleSheet(velocityTracker.calculateVelocity())
                    onSheetEnabledChange(false)
                    return
                }

                else -> drag(change, change.positionChange().y)
            }
        }
    }

    private fun settleSheet(velocity: Velocity) {
        // Undispatched: the sheet has to get the fling before it is disabled
        coroutineScope.launch(start = CoroutineStart.UNDISPATCHED) {
            val consumed = nestedScrollDispatcher.dispatchPreFling(velocity)
            if (consumed == Velocity.Zero) nestedScrollDispatcher.dispatchPostFling(consumed, velocity)
        }
    }
}

/** The same time as in the draggable elements of Compose. */
private const val POINTER_STOPPED_MILLIS = 40L