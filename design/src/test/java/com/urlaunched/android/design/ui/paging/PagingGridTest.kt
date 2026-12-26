package com.urlaunched.android.design.ui.paging

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.width
import androidx.paging.LoadState
import kotlinx.coroutines.flow.flowOf
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PagingGridTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `placeholder takes its span`() {
        val flow = flowOf(pagingData(refresh = LoadState.Loading))
        composeRule.setContent {
            PagingVerticalGrid(
                modifier = Modifier.size(300.dp),
                pagingDataFlow = flow,
                columns = GridCells.Fixed(2),
                placeholderItem = { index ->
                    Box(modifier = Modifier.testTag("placeholder $index").fillMaxWidth().height(20.dp))
                },
                placeholderSpan = { index -> GridItemSpan(if (index == 0) maxLineSpan else 1) },
                item = { _: String -> },
                showSnackbar = {}
            )
        }

        assertEquals(300.dp, composeRule.onNodeWithTag("placeholder 0").getUnclippedBoundsInRoot().width)
        assertEquals(150.dp, composeRule.onNodeWithTag("placeholder 1").getUnclippedBoundsInRoot().width)
    }

    @Test
    fun `pull to refresh tells the app`() {
        var refreshes = 0
        val flow = flowOf(pagingData(items = listOf("item")))
        composeRule.setContent {
            PagingPullRefreshVerticalGrid(
                modifier = Modifier.testTag("grid").size(400.dp),
                pagingDataFlow = flow,
                columns = GridCells.Fixed(2),
                placeholderItem = {},
                item = { _: String -> Box(modifier = Modifier.size(20.dp)) },
                showSnackbar = {},
                onRefresh = { refreshes++ }
            )
        }

        composeRule.onNodeWithTag("grid").performTouchInput { swipeDown() }
        composeRule.waitForIdle()

        assertEquals(1, refreshes)
    }
}