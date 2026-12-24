package com.urlaunched.android.design.ui.paging

import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasProgressBarRangeInfo
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.unit.dp
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingSource
import androidx.paging.PagingState
import kotlinx.coroutines.CompletableDeferred
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner

@RunWith(ParameterizedRobolectricTestRunner::class)
internal class PagingPullRefreshTest(private val container: PagingTestContainer) {
    @get:Rule
    val composeRule = createComposeRule()

    private val refreshIndicator = hasProgressBarRangeInfo(ProgressBarRangeInfo.Indeterminate)

    @Test
    fun `indicator stays until the refresh ends`() {
        val refresh = CompletableDeferred<Unit>()
        var loads = 0
        val pager = Pager(PagingConfig(pageSize = 1)) {
            TestPagingSource(onLoad = { if (loads++ > 0) refresh.await() })
        }
        composeRule.setContent {
            container.Content(
                PagingTestArgs(flow = pager.flow, modifier = Modifier.testTag("container").size(400.dp))
            )
        }
        composeRule.onNodeWithTag("item").assertIsDisplayed()

        composeRule.onNodeWithTag("container").performTouchInput { swipeDown() }
        composeRule.waitForIdle()
        composeRule.mainClock.advanceTimeBy(5_000)
        composeRule.onNode(refreshIndicator).assertExists()

        refresh.complete(Unit)
        composeRule.waitForIdle()
        composeRule.mainClock.advanceTimeBy(5_000)
        composeRule.onNode(refreshIndicator).assertDoesNotExist()
    }

    private class TestPagingSource(private val onLoad: suspend () -> Unit) : PagingSource<Int, String>() {
        override suspend fun load(params: LoadParams<Int>): LoadResult<Int, String> {
            onLoad()
            return LoadResult.Page(data = listOf("item"), prevKey = null, nextKey = null)
        }

        override fun getRefreshKey(state: PagingState<Int, String>): Int? = null
    }

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun containers(): List<Array<Any>> = listOf(
            arrayOf(PagingTestContainer.PULL_REFRESH_COLUMN),
            arrayOf(PagingTestContainer.PULL_REFRESH_VERTICAL_GRID)
        )
    }
}