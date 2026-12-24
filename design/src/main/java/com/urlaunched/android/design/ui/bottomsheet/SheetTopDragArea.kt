package com.urlaunched.android.design.ui.bottomsheet

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitVerticalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.verticalDrag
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
 * as [onSheetEnabledChange] says, for a gesture in the top area, which moves the sheet as a nested scroll.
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
    private var isPressed = false
    private var isScrolledByContent = false

    init {
        delegate(nestedScrollModifierNode(connection = this, dispatcher = nestedScrollDispatcher))
        delegate(SuspendingPointerInputModifierNode { awaitEachGesture { handleGesture() } })
    }

    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
        if (source == NestedScrollSource.UserInput) isScrolledByContent = true
        return Offset.Zero
    }

    override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
        // The sheet gets this fling after this node, there is nothing more to wait for
        if (!isPressed) onSheetEnabledChange(false)
        return Velocity.Zero
    }

    private suspend fun AwaitPointerEventScope.handleGesture() {
        val down = awaitFirstDown(requireUnconsumed = false)
        val isInTopArea = down.position.y <= height.toPx()
        onSheetEnabledChange(isInTopArea)
        if (!isInTopArea) return

        isPressed = true
        isScrolledByContent = false
        try {
            dragSheet(down.id)
        } finally {
            isPressed = false
            // A list in the top area gives the sheet its fling later
            if (!isScrolledByContent) onSheetEnabledChange(false)
        }
    }

    private suspend fun AwaitPointerEventScope.dragSheet(pointerId: PointerId) {
        val velocityTracker = VelocityTracker()
        var position = Offset.Zero

        fun drag(change: PointerInputChange, y: Float) {
            val delta = Offset(x = 0f, y = y)
            change.consume()
            // The element moves together with the finger, its own coordinates would give no velocity
            position += delta
            velocityTracker.addPosition(change.uptimeMillis, position)

            val consumed = nestedScrollDispatcher.dispatchPreScroll(delta, NestedScrollSource.UserInput)
            nestedScrollDispatcher.dispatchPostScroll(consumed, delta - consumed, NestedScrollSource.UserInput)
        }

        val dragStart = awaitVerticalTouchSlopOrCancellation(pointerId) { change, overSlop -> drag(change, overSlop) }
        if (dragStart != null) {
            verticalDrag(dragStart.id) { change -> drag(change, change.positionChange().y) }
            settleSheet(velocityTracker.calculateVelocity())
        } else {
            while (currentEvent.changes.any { it.pressed }) awaitPointerEvent()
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