package com.urlaunched.android.design.ui.scrollbar

import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import com.urlaunched.android.design.ui.scrollbar.controller.LazyGridStateController
import com.urlaunched.android.design.ui.scrollbar.controller.rememberLazyGridStateController
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class LazyGridStateControllerTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `thumb of a vertical grid follows the hidden part of a row`() {
        val state = LazyGridState(firstVisibleItemIndex = 0, firstVisibleItemScrollOffset = 25)
        lateinit var controller: LazyGridStateController
        composeRule.setContent {
            LazyVerticalGrid(modifier = Modifier.size(200.dp), columns = GridCells.Fixed(2), state = state) {
                items(20) { Box(modifier = Modifier.height(50.dp)) }
            }
            controller = rememberLazyGridStateController(
                state = state,
                thumbMinLength = 0.1f,
                thumbMaxLength = 1f,
                alwaysShowScrollBar = true,
                selectionMode = ScrollbarSelectionMode.Thumb,
                orientation = Orientation.Vertical
            )
        }

        // Half of one row of ten is hidden
        composeRule.runOnIdle { assertEquals(0.05f, controller.thumbOffsetNormalized.value, 0.001f) }
    }
}