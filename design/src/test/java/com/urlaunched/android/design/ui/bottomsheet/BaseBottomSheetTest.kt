package com.urlaunched.android.design.ui.bottomsheet

import android.view.MotionEvent
import android.view.View
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pinch
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.math.abs

/** The screen of the tests is 400 x 800 dp, the content of the sheet is 400 dp high. */
@RunWith(RobolectricTestRunner::class)
class BaseBottomSheetTest {
    @get:Rule
    val composeRule = createComposeRule()

    private var isShow by mutableStateOf(true)
    private var dismissals = 0
    private var allowSwipeToDismiss by mutableStateOf(true)

    @Test
    fun `sheet follows isShow`() {
        setSheet { BaseBottomSheet(isShow = isShow, onDismiss = {}) { Content() } }
        assertEquals(400.dp, composeRule.onNodeWithTag(CONTENT).getUnclippedBoundsInRoot().top)

        isShow = false
        waitForAnimation()

        composeRule.onNodeWithTag(CONTENT).assertDoesNotExist()
    }

    @Test
    fun `swipe down dismisses the sheet`() {
        setSheet { BaseBottomSheet(isShow = isShow, onDismiss = { dismissals++ }) { Content() } }

        composeRule.onNodeWithTag(CONTENT).performTouchInput { swipeDown() }
        waitForAnimation()

        assertEquals(1, dismissals)
    }

    @Test
    fun `swipe does nothing when it is not allowed`() {
        setSheet {
            BaseBottomSheet(isShow = isShow, onDismiss = { dismissals++ }, allowSwipeToDismiss = false) { Content() }
        }

        composeRule.onNodeWithTag(CONTENT).performTouchInput { swipeDown() }
        waitForAnimation()

        assertEquals(0, dismissals)
        composeRule.onNodeWithTag(CONTENT).assertIsDisplayed()
    }

    @Test
    fun `restricted sheet is dragged only by its top area`() {
        setSheet { RestrictedSheet { Content() } }

        // The top area is not active any more after a tap
        composeRule.onNodeWithTag(CONTENT).performTouchInput { click(Offset(200f, 40f)) }
        composeRule.onNodeWithTag(CONTENT).dragDown(startY = 60f)
        assertEquals(400.dp, composeRule.onNodeWithTag(CONTENT).getUnclippedBoundsInRoot().top)

        composeRule.onNodeWithTag(CONTENT).performTouchInput { up() }
        composeRule.onNodeWithTag(CONTENT).dragDown(startY = 40f)
        val top = composeRule.onNodeWithTag(CONTENT).getUnclippedBoundsInRoot().top
        assertTrue("top $top", top > 600.dp)

        composeRule.onNodeWithTag(CONTENT).performTouchInput { up() }
        waitForAnimation()
        assertEquals(1, dismissals)
    }

    @Test
    fun `list in a restricted sheet scrolls and does not drag the sheet`() {
        val listState = LazyListState(firstVisibleItemIndex = 5)
        setSheet { RestrictedSheet { ListContent(listState) } }

        // The second swipe starts with the list at its top
        repeat(2) {
            composeRule.onNodeWithTag(CONTENT).performTouchInput { swipeDown(startY = 60f, endY = 390f) }
            waitForAnimation()
        }

        assertEquals(0, listState.firstVisibleItemIndex)
        assertEquals(0, dismissals)
        assertEquals(400.dp, composeRule.onNodeWithTag(CONTENT).getUnclippedBoundsInRoot().top)
    }

    @Test
    fun `list in the top area of a restricted sheet drags the sheet when it is at its start`() {
        setSheet { RestrictedSheet { ListContent(LazyListState()) } }

        composeRule.onNodeWithTag(CONTENT).dragDown(startY = 40f)
        val top = composeRule.onNodeWithTag(CONTENT).getUnclippedBoundsInRoot().top
        assertTrue("top $top", top > 600.dp)

        composeRule.onNodeWithTag(CONTENT).performTouchInput { up() }
        waitForAnimation()
        assertEquals(1, dismissals)
    }

    @Test
    fun `content of a restricted sheet can be zoomed`() {
        var zoom = 1f
        setSheet {
            val zoomState = rememberTransformableState { change, _, _ -> zoom *= change }
            RestrictedSheet { Content(modifier = Modifier.transformable(zoomState)) }
        }

        composeRule.onNodeWithTag(CONTENT).performTouchInput {
            pinch(
                start0 = Offset(200f, 180f),
                end0 = Offset(200f, 80f),
                start1 = Offset(200f, 220f),
                end1 = Offset(200f, 380f)
            )
        }

        assertTrue("zoom $zoom", zoom > 2f)
        assertEquals(400.dp, composeRule.onNodeWithTag(CONTENT).getUnclippedBoundsInRoot().top)
    }

    @Test
    fun `android view in a restricted sheet gets the whole vertical pan`() {
        val actions = mutableListOf<Int>()
        setSheet {
            RestrictedSheet {
                AndroidView(
                    modifier = Modifier.testTag(CONTENT).fillMaxWidth().height(400.dp),
                    factory = { context ->
                        View(context).apply {
                            setOnTouchListener { _, event -> actions.add(event.actionMasked) }
                        }
                    }
                )
            }
        }

        composeRule.onNodeWithTag(CONTENT).dragDown(startY = 60f)
        composeRule.onNodeWithTag(CONTENT).performTouchInput { up() }
        waitForAnimation()

        assertEquals(
            listOf(MotionEvent.ACTION_DOWN) + List(10) { MotionEvent.ACTION_MOVE } + MotionEvent.ACTION_UP,
            actions
        )
        assertEquals(400.dp, composeRule.onNodeWithTag(CONTENT).getUnclippedBoundsInRoot().top)
    }

    @Test
    fun `second finger does not change a drag of the top area`() {
        setSheet { RestrictedSheet { Content() } }
        val content = composeRule.onNodeWithTag(CONTENT)

        content.performTouchInput { down(Offset(200f, 40f)) }
        content.moveDown(step = 7f)
        val top = contentTop()
        assertTrue("top $top", top > 400.dp)
        content.performTouchInput { down(1, Offset(100f, 120f)) }
        content.moveDown(pointerId = 1, step = 5f)
        assertEquals(top, contentTop())

        content.moveDown(step = 7f)
        assertEquals(top + 70.dp, contentTop())
        content.moveDown(step = -13f)
        content.performTouchInput { up(0) }
        waitForAnimation()
        assertEquals(400.dp, contentTop())
        content.performTouchInput { up(1) }
        waitForAnimation()

        assertEquals(0, dismissals)
        assertOnlyTopAreaDrags()
    }

    @Test
    fun `finger in the top area does not start a drag when another one is below it`() {
        setSheet { RestrictedSheet { Content() } }
        val content = composeRule.onNodeWithTag(CONTENT)

        content.performTouchInput {
            down(0, Offset(100f, 200f))
            down(1, Offset(200f, 40f))
        }
        content.moveDown(pointerId = 1)

        assertEquals(400.dp, contentTop())
        content.performTouchInput {
            up(0)
            up(1)
        }
        assertOnlyTopAreaDrags()
    }

    @Test
    fun `sheet goes back after a cancelled drag`() {
        setSheet { RestrictedSheet { Content() } }
        val content = composeRule.onNodeWithTag(CONTENT)

        content.performTouchInput { down(Offset(200f, 40f)) }
        content.moveDown(step = 7f)
        assertTrue("top ${contentTop()}", contentTop() > 400.dp)
        content.performTouchInput { cancel() }
        waitForAnimation()

        assertOnlyTopAreaDrags()
    }

    @Test
    fun `sheet goes back when the swipe is switched off during a drag`() {
        setSheet { RestrictedSheet { Content() } }
        val content = composeRule.onNodeWithTag(CONTENT)

        content.dragDown(startY = 40f)
        allowSwipeToDismiss = false
        waitForAnimation()
        content.performTouchInput { up() }
        waitForAnimation()
        assertEquals(400.dp, contentTop())
        assertEquals(0, dismissals)

        content.dragDown(startY = 40f)
        assertEquals(400.dp, contentTop())
        content.performTouchInput { up() }

        allowSwipeToDismiss = true
        waitForAnimation()
        assertOnlyTopAreaDrags()
    }

    @Test
    fun `sheet that is dragged everywhere goes back when the swipe is switched off`() {
        setSheet {
            BaseBottomSheet(
                isShow = isShow,
                onDismiss = { dismissals++ },
                allowSwipeToDismiss = allowSwipeToDismiss
            ) { Content() }
        }
        val content = composeRule.onNodeWithTag(CONTENT)

        listOf(2f, 7f, 30f).forEach { step ->
            content.performTouchInput { down(Offset(200f, 100f)) }
            content.moveDown(step = step)
            assertTrue("top ${contentTop()}", contentTop() > 400.dp)
            allowSwipeToDismiss = false
            waitForAnimation()
            content.performTouchInput { up() }
            waitForAnimation()

            assertEquals(400.dp, contentTop())
            allowSwipeToDismiss = true
            waitForAnimation()
        }
        assertEquals(0, dismissals)
    }

    @Test
    fun `sheet settles when its content is replaced during a drag`() {
        var isList by mutableStateOf(true)
        setSheet {
            RestrictedSheet { if (isList) ListContent(remember { LazyListState() }) else Content() }
        }
        val content = composeRule.onNodeWithTag(CONTENT)

        content.performTouchInput { down(Offset(200f, 40f)) }
        content.moveDown(step = 7f)
        assertTrue("top ${contentTop()}", contentTop() > 400.dp)
        isList = false
        waitForAnimation()
        composeRule.onNodeWithTag(CONTENT).performTouchInput { up() }
        waitForAnimation()

        assertOnlyTopAreaDrags()
    }

    @Test
    fun `only the top area drags after a fling of a list in it`() {
        val listState = LazyListState()
        setSheet { RestrictedSheet { ListContent(listState) } }

        composeRule.onNodeWithTag(CONTENT).performTouchInput { swipe(Offset(200f, 45f), Offset(200f, 0f), 50) }
        waitForAnimation()

        assertTrue(listState.canScrollBackward)
        composeRule.runOnIdle { listState.requestScrollToItem(0) }
        assertOnlyTopAreaDrags()
    }

    @Test
    fun `sheet stays under a finger that comes right after a tap`() {
        setSheet { RestrictedSheet { Content() } }
        val content = composeRule.onNodeWithTag(CONTENT)

        composeRule.mainClock.autoAdvance = false
        content.performTouchInput { click(Offset(200f, 40f)) }
        composeRule.mainClock.advanceTimeByFrame()
        content.performTouchInput { down(Offset(200f, 40f)) }
        repeat(8) {
            content.performTouchInput { moveBy(Offset(0f, 10f)) }
            composeRule.mainClock.advanceTimeByFrame()
        }
        val top = contentTop()
        assertTrue("top $top", top > 400.dp)
        composeRule.mainClock.advanceTimeBy(1_000)

        assertEquals(top, contentTop())
        composeRule.mainClock.autoAdvance = true
        content.performTouchInput { up() }
    }

    @Test
    fun `list does not drag a sheet that can not be swiped`() {
        setSheet {
            BaseBottomSheet(isShow = isShow, onDismiss = { dismissals++ }, allowSwipeToDismiss = false) {
                ListContent(LazyListState())
            }
        }

        composeRule.onNodeWithTag(CONTENT).dragDown(startY = 40f)

        assertEquals(400.dp, contentTop())
    }

    @Test
    fun `top area moves a sheet between its two heights`() {
        setSheet {
            BaseBottomSheet(
                isShow = isShow,
                onDismiss = { dismissals++ },
                skipPartiallyExpanded = false,
                partiallyExpandedFraction = 0.25f,
                topDragAreaHeight = 50.dp
            ) { Content() }
        }
        val content = composeRule.onNodeWithTag(CONTENT)

        content.performTouchInput { down(Offset(200f, 40f)) }
        content.moveDown(step = 20f)
        // Stands still, so that the speed does not dismiss it
        content.performTouchInput { advanceEventTime(500) }
        content.performTouchInput { up() }
        waitForAnimation()
        assertEquals(600.dp, contentTop())

        content.performTouchInput { down(Offset(200f, 40f)) }
        content.moveDown(step = -20f)
        content.performTouchInput { up() }
        waitForAnimation()

        assertEquals(400.dp, contentTop())
        assertEquals(0, dismissals)
    }

    @Test
    fun `narrow content stands at the start of the sheet`() {
        var isFloatingShown by mutableStateOf(false)
        setSheet {
            BaseBottomSheet(
                isShow = isShow,
                onDismiss = {},
                topFloatingContent = if (isFloatingShown) {
                    { Box(modifier = Modifier.size(100.dp)) }
                } else {
                    null
                }
            ) { Box(modifier = Modifier.testTag(CONTENT).size(100.dp)) }
        }
        val bounds = DpRect(left = 0.dp, top = 700.dp, right = 100.dp, bottom = 800.dp)
        assertEquals(bounds, composeRule.onNodeWithTag(CONTENT).getUnclippedBoundsInRoot())

        isFloatingShown = true
        waitForAnimation()

        assertEquals(bounds, composeRule.onNodeWithTag(CONTENT).getUnclippedBoundsInRoot())
    }

    @Test
    fun `padding and insets are between the sheet and its content`() {
        setSheet {
            BaseBottomSheet(
                modifier = Modifier.testTag(SHEET),
                isShow = isShow,
                onDismiss = {},
                contentPadding = PaddingValues(10.dp),
                contentWindowInsets = { WindowInsets(bottom = 30.dp) }
            ) { Content() }
        }

        val sheet = composeRule.onNodeWithTag(SHEET).getUnclippedBoundsInRoot()
        val content = composeRule.onNodeWithTag(CONTENT).getUnclippedBoundsInRoot()
        assertEquals(DpRect(left = 0.dp, top = 350.dp, right = 400.dp, bottom = 800.dp), sheet)
        assertEquals(DpRect(left = 10.dp, top = 360.dp, right = 390.dp, bottom = 760.dp), content)
    }

    @Test
    fun `floating content is centered above the sheet`() {
        setSheet {
            BaseBottomSheet(
                isShow = isShow,
                onDismiss = {},
                topFloatingContent = { Box(modifier = Modifier.testTag(FLOATING).size(100.dp)) }
            ) { Content() }
        }

        assertEquals(
            DpRect(left = 150.dp, top = 300.dp, right = 250.dp, bottom = 400.dp),
            composeRule.onNodeWithTag(FLOATING).getUnclippedBoundsInRoot()
        )
        assertEquals(400.dp, composeRule.onNodeWithTag(CONTENT).getUnclippedBoundsInRoot().top)
    }

    @Test
    fun `tap beside the floating content dismisses the sheet`() {
        setSheet {
            BaseBottomSheet(
                isShow = isShow,
                onDismiss = { dismissals++ },
                topFloatingContent = { Box(modifier = Modifier.testTag(FLOATING).size(100.dp)) }
            ) { Content() }
        }

        composeRule.onNodeWithTag(FLOATING).performTouchInput { click() }
        waitForAnimation()
        assertEquals(0, dismissals)

        composeRule.onNodeWithTag(FLOATING).performTouchInput { click(Offset(-100f, 50f)) }
        waitForAnimation()
        assertEquals(1, dismissals)
    }

    @Test
    fun `content keeps its state when floating content appears and disappears`() {
        val states = mutableSetOf<Any>()
        var isFloatingShown by mutableStateOf(false)
        setSheet {
            BaseBottomSheet(
                isShow = isShow,
                onDismiss = {},
                topFloatingContent = if (isFloatingShown) {
                    { Box(modifier = Modifier.testTag(FLOATING).size(100.dp)) }
                } else {
                    null
                }
            ) {
                states += remember { Any() }
                Content()
            }
        }

        isFloatingShown = true
        waitForAnimation()
        composeRule.onNodeWithTag(FLOATING).assertIsDisplayed()
        isFloatingShown = false
        waitForAnimation()

        assertEquals(1, states.size)
    }

    @Test
    fun `slow drag dismisses the sheet when it is long enough`() {
        setSheet { DismissibleSheet { Content() } }

        assertEquals(DISMISSED_BY_DRAG, DISMISSED_BY_DRAG.mapValues { (drag, _) -> isDismissedAfterHold(drag) })
    }

    @Test
    fun `slow drag of the top area dismisses the sheet when it is long enough`() {
        setSheet { DismissibleSheet(topDragAreaHeight = 50.dp) { Content() } }

        assertEquals(DISMISSED_BY_DRAG, DISMISSED_BY_DRAG.mapValues { (drag, _) -> isDismissedAfterHold(drag) })
    }

    @Test
    fun `fling of the top area dismisses the sheet unless the finger stood still before the release`() {
        setSheet { DismissibleSheet(topDragAreaHeight = 50.dp) { Content() } }

        // The time between the last move and the release: a finger that stands still sends no events
        val dismissed = mapOf(0L to true, 16L to true, 300L to false)
        assertEquals(dismissed, dismissed.mapValues { (pauseMillis, _) -> isDismissedAfterPause(pauseMillis) })
    }

    @Test
    fun `slow drag of a list at its start dismisses the sheet when it is long enough`() {
        setSheet { DismissibleSheet { ListContent(remember { LazyListState() }) } }

        assertEquals(DISMISSED_BY_DRAG, DISMISSED_BY_DRAG.mapValues { (drag, _) -> isDismissedAfterHold(drag) })
    }

    @Test
    fun `only the place of the release counts after a drag back up`() {
        setSheet { DismissibleSheet { Content() } }

        assertTrue(isDismissedAfterHold(0.8f, 0.6f))
        assertTrue(isDismissedAfterHold(0.8f, 0.3f))
        assertFalse(isDismissedAfterHold(0.8f, 0.1f))
    }

    @Test
    fun `release during a drag back up opens the sheet`() {
        setSheet { DismissibleSheet { Content() } }
        val content = composeRule.onNodeWithTag(CONTENT)

        content.performTouchInput { down(Offset(200f, 40f)) }
        dragContentTo(400.dp + 400.dp * 0.8f)
        content.moveDown(step = -10f)
        assertTrue("top ${contentTop()}", contentTop() > 600.dp)
        content.performTouchInput { up() }
        waitForAnimation()

        assertEquals(400.dp, contentTop())
        assertEquals(0, dismissals)
    }

    @Test
    fun `sheet touched while it opens goes on opening`() {
        setSheet { DismissibleSheet { Content() } }

        val heights = (0..20).mapNotNull(::touchOpeningSheet)

        assertTrue("$heights", heights.any { it < 200.dp } && heights.any { it > 200.dp })
    }

    @Test
    fun `slow drag moves a sheet with two heights to the next one`() {
        setSheet {
            BaseBottomSheet(
                isShow = isShow,
                onDismiss = { dismissals++ },
                skipPartiallyExpanded = false,
                partiallyExpandedFraction = 0.25f,
                swipeToDismissFraction = 0.1f
            ) { Content() }
        }

        // Where the sheet is released one time after another, and where it goes from there
        val drags = listOf(
            430.dp to 400.dp,
            450.dp to 600.dp,
            570.dp to 600.dp,
            550.dp to 400.dp,
            540.dp to 600.dp,
            440.dp to 400.dp,
            540.dp to 600.dp
        )
        val ends = drags.map { (top, _) ->
            dragAndHold(top)
            top to contentTop()
        }
        assertEquals(drags, ends)

        dragAndHold(740.dp)
        assertEquals(1, dismissals)
    }

    private fun setSheet(sheet: @Composable () -> Unit) {
        composeRule.setContent(sheet)
        waitForAnimation()
        composeRule.onNodeWithTag(CONTENT).assertIsDisplayed()
    }

    /** Each move is an own injection: the compose rule does not recompose between the events of one. */
    private fun SemanticsNodeInteraction.dragDown(startY: Float) {
        performTouchInput { down(Offset(200f, startY)) }
        moveDown()
    }

    private fun SemanticsNodeInteraction.moveDown(pointerId: Int = 0, step: Float = 30f) {
        repeat(10) {
            performTouchInput { moveBy(pointerId, Offset(0f, step)) }
        }
        composeRule.waitForIdle()
    }

    private fun contentTop() = composeRule.onNodeWithTag(CONTENT).getUnclippedBoundsInRoot().top

    /** Opens the sheet and touches it after the [frames]. Returns its height then, null if it was not touched. */
    private fun touchOpeningSheet(frames: Int): Dp? {
        isShow = false
        waitForAnimation()
        dismissals = 0
        composeRule.mainClock.autoAdvance = false
        isShow = true
        val content = composeRule.onNodeWithTag(CONTENT)
        composeRule.mainClock.advanceTimeUntil { content.isDisplayed() }
        repeat(frames) { composeRule.mainClock.advanceTimeByFrame() }

        val height = 800.dp - contentTop()
        // Lower than the fraction for a dismissal it goes back
        val isOpening = height > 80.dp && height < 400.dp
        if (isOpening) content.performTouchInput { click(Offset(200f, 40f)) }
        composeRule.mainClock.autoAdvance = true
        waitForAnimation()

        assertEquals("touched with a height of $height", 0, dismissals)
        assertEquals("touched with a height of $height", 400.dp, contentTop())
        return height.takeIf { isOpening }
    }

    /** Opens the sheet, drags it by each of the parts of its height, holds it for a moment and releases it. */
    private fun isDismissedAfterHold(vararg fractions: Float): Boolean {
        isShow = true
        dismissals = 0
        waitForAnimation()
        assertEquals(400.dp, contentTop())

        dragAndHold(fractions.map { 400.dp + 400.dp * it })
        return dismissals == 1
    }

    /** Opens the sheet, drags it by a tenth of its height and releases it after a pause without events. */
    private fun isDismissedAfterPause(pauseMillis: Long): Boolean {
        isShow = true
        dismissals = 0
        waitForAnimation()
        val content = composeRule.onNodeWithTag(CONTENT)
        content.performTouchInput { down(Offset(200f, 40f)) }
        dragContentTo(440.dp)

        content.performTouchInput {
            advanceEventTime(pauseMillis)
            up()
        }
        waitForAnimation()
        return dismissals == 1
    }

    private fun dragAndHold(top: Dp) = dragAndHold(listOf(top))

    private fun dragAndHold(tops: List<Dp>) {
        val content = composeRule.onNodeWithTag(CONTENT)
        content.performTouchInput { down(Offset(200f, 40f)) }
        tops.forEach(::dragContentTo)
        // A finger that stands still sends events too
        repeat(5) { content.performTouchInput { move(delayMillis = 100) } }
        content.performTouchInput { up() }
        waitForAnimation()
    }

    /** The first moves are lost in the touch slop, so it goes on until the content is there. */
    private fun dragContentTo(top: Dp) {
        repeat(100) {
            val rest = (top - contentTop()).value
            if (abs(rest) < 0.5f) return

            composeRule.onNodeWithTag(CONTENT)
                .performTouchInput { moveBy(0, Offset(0f, rest.coerceIn(-20f, 20f))) }
            composeRule.waitForIdle()
        }
        fail("The content is at ${contentTop()} and not at $top")
    }

    private fun assertOnlyTopAreaDrags() {
        val content = composeRule.onNodeWithTag(CONTENT)
        assertEquals(400.dp, contentTop())

        content.dragDown(startY = 60f)
        assertEquals(400.dp, contentTop())
        content.performTouchInput { up() }
        waitForAnimation()
        assertEquals(400.dp, contentTop())

        content.dragDown(startY = 40f)
        assertTrue("top ${contentTop()}", contentTop() > 600.dp)
        content.performTouchInput { up() }
        waitForAnimation()
        assertEquals(1, dismissals)
    }

    private fun waitForAnimation() {
        composeRule.waitForIdle()
        composeRule.mainClock.advanceTimeBy(1_000)
        composeRule.waitForIdle()
    }

    @Composable
    private fun RestrictedSheet(content: @Composable () -> Unit) {
        BaseBottomSheet(
            isShow = isShow,
            onDismiss = { dismissals++ },
            allowSwipeToDismiss = allowSwipeToDismiss,
            topDragAreaHeight = 50.dp,
            content = content
        )
    }

    @Composable
    private fun DismissibleSheet(topDragAreaHeight: Dp = Dp.Unspecified, content: @Composable () -> Unit) {
        BaseBottomSheet(
            isShow = isShow,
            onDismiss = {
                dismissals++
                isShow = false
            },
            topDragAreaHeight = topDragAreaHeight,
            content = content
        )
    }

    @Composable
    private fun Content(modifier: Modifier = Modifier) {
        Box(modifier = modifier.testTag(CONTENT).fillMaxWidth().height(400.dp))
    }

    @Composable
    private fun ListContent(state: LazyListState) {
        LazyColumn(modifier = Modifier.testTag(CONTENT).fillMaxWidth().height(400.dp), state = state) {
            items(20) { Box(modifier = Modifier.height(50.dp)) }
        }
    }

    private companion object {
        const val CONTENT = "content"
        const val SHEET = "sheet"
        const val FLOATING = "floating"

        /** The part of the height by which the sheet is dragged, and whether this dismisses it. */
        val DISMISSED_BY_DRAG = mapOf(
            0.1f to false,
            0.18f to false,
            0.22f to true,
            0.45f to true,
            0.55f to true,
            0.65f to true,
            0.78f to true,
            0.9f to true
        )
    }
}