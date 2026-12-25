package com.urlaunched.android.design.ui.clickable

import android.os.SystemClock
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DebouncedClickableTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `second click counts only after the debounce time`() {
        var clicks = 0
        composeRule.setContent {
            Box(modifier = Modifier.testTag("button").size(48.dp).debouncedClickable { clicks++ })
        }
        val button = composeRule.onNodeWithTag("button")

        SystemClock.setCurrentTimeMillis(10_000)
        button.performClick()
        button.performClick()
        assertEquals(1, clicks)

        SystemClock.setCurrentTimeMillis(10_000 + DEFAULT_ACTION_DEBOUNCE_TIME * 2)
        button.performClick()
        assertEquals(2, clicks)
    }
}