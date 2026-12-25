package com.urlaunched.android.design.ui.counter

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.performSemanticsAction
import com.urlaunched.android.design.ui.counter.ui.TimeCounterContainer
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class TimeCounterContainerTest {
    @get:Rule
    val composeRule = createComposeRule()

    private var minutes by mutableIntStateOf(60)
    private var step by mutableIntStateOf(15)

    @Test
    fun `each click changes the present time`() {
        composeRule.setContent {
            // The lambda belongs to the time of this composition
            val currentMinutes = minutes
            TimeCounterContainer(
                timeValue = "$currentMinutes",
                onTimeChange = { minutes = currentMinutes + it },
                timeChangeMinutes = step,
                reduceIcon = {},
                increaseIcon = {},
                counterValueContainer = {}
            )
        }

        repeat(2) { click(INCREASE) }
        assertEquals(90, minutes)

        repeat(3) { click(REDUCE) }
        assertEquals(45, minutes)

        step = 30
        click(INCREASE)
        assertEquals(75, minutes)
    }

    private fun click(button: Int) {
        composeRule.onAllNodes(hasClickAction())[button].performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
    }

    private companion object {
        const val REDUCE = 0
        const val INCREASE = 1
    }
}