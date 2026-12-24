package com.urlaunched.android.design.ui.bottomsheet

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScrollModifierNode
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.SuspendingPointerInputModifierNode
import androidx.compose.ui.node.DelegatingNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import kotlin.math.abs

private val DefaultTopAreaHeight = 56.dp

/**
 * Lets the user drag a [BaseBottomSheet] only by the top [topAreaHeight] of the element, for a sheet with a list, a map
 * or another content that has its own vertical gestures. Use it on the `modifier` of the sheet or on its content.
 *
 * It does not stop a partially expanded sheet from being expanded when its content is scrolled up.
 */
fun Modifier.restrictSheetDragToTopArea(topAreaHeight: Dp = DefaultTopAreaHeight): Modifier =
    this then RestrictSheetDragElement(topAreaHeight)

private data class RestrictSheetDragElement(private val topAreaHeight: Dp) :
    ModifierNodeElement<RestrictSheetDragNode>() {
    override fun create() = RestrictSheetDragNode(topAreaHeight)

    override fun update(node: RestrictSheetDragNode) {
        node.topAreaHeight = topAreaHeight
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "restrictSheetDragToTopArea"
        properties["topAreaHeight"] = topAreaHeight
    }
}

private class RestrictSheetDragNode(var topAreaHeight: Dp) : DelegatingNode() {
    private var isDragAllowed = true

    // The sheet moves by what the scrollable content leaves over, below the top area nothing is left for it
    private val nestedScrollConnection = object : NestedScrollConnection {
        override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset =
            if (isDragAllowed) Offset.Zero else available.copy(x = 0f)

        override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity =
            if (isDragAllowed) Velocity.Zero else available.copy(x = 0f)
    }

    init {
        delegate(nestedScrollModifierNode(connection = nestedScrollConnection, dispatcher = null))
        delegate(
            SuspendingPointerInputModifierNode {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    isDragAllowed = down.position.y <= topAreaHeight.toPx()

                    if (!isDragAllowed) {
                        do {
                            // The content has already handled the event, the sheet gets it after this node
                            val changes = awaitPointerEvent().changes
                            if (changes.any { abs(it.position.y - down.position.y) >= viewConfiguration.touchSlop }) {
                                changes.forEach { it.consume() }
                            }
                        } while (changes.any { it.pressed })
                    }
                }
            }
        )
    }
}