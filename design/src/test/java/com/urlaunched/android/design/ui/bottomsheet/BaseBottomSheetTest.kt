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
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pinch
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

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
    }
}