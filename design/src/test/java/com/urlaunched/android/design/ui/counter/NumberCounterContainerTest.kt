package com.urlaunched.android.design.ui.counter

import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import com.urlaunched.android.design.ui.counter.ui.NumberCounterContainer
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class NumberCounterContainerTest {
    @get:Rule
    val composeRule = createComposeRule()

    private var count by mutableIntStateOf(0)
    private var enabled by mutableStateOf(true)
    private val changes = mutableListOf<Int>()

    private val reduceButton get() = composeRule.onAllNodes(hasClickAction())[0]
    private val increaseButton get() = composeRule.onAllNodes(hasClickAction())[1]

    @Test
    fun `tap changes the count by one step`() {
        setCounter(initialCount = 5)

        increaseButton.tap()
        increaseButton.tap()
        reduceButton.tap()

        assertEquals(listOf(1, 1, -1), changes)
    }

    @Test
    fun `each button has its own icon`() {
        setCounter(initialCount = 5)

        reduceButton.assertTextEquals("-")
        increaseButton.assertTextEquals("+")
    }

    @Test
    fun `accessibility click changes the count by one step`() {
        setCounter(initialCount = 5)

        increaseButton.performSemanticsAction(SemanticsActions.OnClick)
        composeRule.mainClock.advanceTimeBy(5_000)
        reduceButton.performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()

        assertEquals(listOf(1, -1), changes)
    }

    @Test
    fun `button that can not change the count is announced as disabled`() {
        setCounter(initialCount = 0)
        reduceButton.assertIsNotEnabled()
        increaseButton.assertIsEnabled()

        reduceButton.performSemanticsAction(SemanticsActions.OnClick)
        assertEquals(emptyList<Int>(), changes)

        increaseButton.performSemanticsAction(SemanticsActions.OnClick)
        reduceButton.assertIsEnabled()

        enabled = false
        composeRule.waitForIdle()
        reduceButton.assertIsNotEnabled()
        increaseButton.assertIsNotEnabled()
        increaseButton.performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        assertEquals(listOf(1), changes)
    }

    @Test
    fun `hold stops at the limits`() {
        setCounter(initialCount = 0)

        increaseButton.hold()
        increaseButton.performTouchInput { up() }
        assertEquals(listOf(1, 3, 3, 3, 2), changes)

        changes.clear()
        reduceButton.hold()
        assertEquals(listOf(-1, -3, -3, -3, -2), changes)
    }

    @Test
    fun `hold ends when the gesture is cancelled`() {
        setCounter(initialCount = 0, maxCount = 1_000)
        increaseButton.hold()

        increaseButton.performTouchInput { cancel() }
        val countAfterCancel = count
        composeRule.mainClock.advanceTimeBy(5_000)

        assertEquals(countAfterCancel, count)
    }

    @Test
    fun `hold ends when the counter is disabled`() {
        setCounter(initialCount = 0, maxCount = 1_000)
        increaseButton.hold()

        enabled = false
        composeRule.waitForIdle()
        val countAfterDisable = count
        composeRule.mainClock.advanceTimeBy(5_000)

        assertEquals(countAfterDisable, count)
    }

    private fun setCounter(initialCount: Int, maxCount: Int = 12) {
        count = initialCount
        composeRule.setContent {
            NumberCounterContainer(
                count = count,
                onHoldStep = 3,
                minCount = 0,
                maxCount = maxCount,
                enabled = enabled,
                onValueChange = {
                    changes += it
                    count += it
                },
                reduceIcon = { Text("-") },
                increaseIcon = { Text("+") },
                counterValueContainer = {}
            )
        }
    }

    private fun SemanticsNodeInteraction.tap() {
        performTouchInput { down(center) }
        performTouchInput { up() }
    }

    private fun SemanticsNodeInteraction.hold() {
        performTouchInput { down(center) }
        repeat(HOLD_STEPS) {
            composeRule.mainClock.advanceTimeBy(1_000)
            composeRule.waitForIdle()
        }
    }

    private companion object {
        const val HOLD_STEPS = 5
    }
}