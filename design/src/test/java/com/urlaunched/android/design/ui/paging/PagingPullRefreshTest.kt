package com.urlaunched.android.design.ui.paging

import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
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
import androidx.paging.PagingData
import androidx.paging.PagingSource
import androidx.paging.PagingState
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.Flow
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import java.io.IOException

@RunWith(ParameterizedRobolectricTestRunner::class)
internal class PagingPullRefreshTest(private val container: PagingTestContainer) {
    @get:Rule
    val composeRule = createComposeRule()

    private val refreshIndicator = hasProgressBarRangeInfo(ProgressBarRangeInfo.Indeterminate)

    @Test
    fun `indicator stays until the refresh ends`() {
        val refresh = CompletableDeferred<Unit>()
        val flow = pagingFlow(onRefresh = { refresh.await() })
        setContainer { flow }

        pullToRefresh()
        composeRule.onNode(refreshIndicator).assertExists()

        refresh.complete(Unit)
        waitForIndicator()
        composeRule.onNode(refreshIndicator).assertDoesNotExist()
    }

    @Test
    fun `indicator ends when the flow is replaced during the refresh`() {
        var flow by mutableStateOf(pagingFlow(onRefresh = { awaitCancellation() }))
        setContainer { flow }
        pullToRefresh()
        composeRule.onNode(refreshIndicator).assertExists()

        flow = pagingFlow(onRefresh = {})
        waitForIndicator()

        composeRule.onNodeWithTag("item").assertIsDisplayed()
        composeRule.onNode(refreshIndicator).assertDoesNotExist()
    }

    @Test
    fun `indicator stays until a flow that replaced the refreshed one is loaded`() {
        val firstLoad = CompletableDeferred<Unit>()
        var flow by mutableStateOf(pagingFlow(onRefresh = { awaitCancellation() }))
        setContainer { flow }
        pullToRefresh()

        flow = pagingFlow(onRefresh = {}, onFirstLoad = { firstLoad.await() })
        waitForIndicator()
        composeRule.onNode(refreshIndicator).assertExists()

        firstLoad.complete(Unit)
        waitForIndicator()
        composeRule.onNodeWithTag("item").assertIsDisplayed()
        composeRule.onNode(refreshIndicator).assertDoesNotExist()
    }

    @Test
    fun `indicator ends when the refresh fails`() {
        val flow = pagingFlow(onRefresh = { throw IOException("Error") })
        setContainer { flow }

        pullToRefresh()

        composeRule.onNode(refreshIndicator).assertDoesNotExist()
    }

    private fun setContainer(flow: () -> Flow<PagingData<String>>) {
        composeRule.setContent {
            container.Content(
                PagingTestArgs(flow = flow(), modifier = Modifier.testTag("container").size(400.dp))
            )
        }
        composeRule.onNodeWithTag("item").assertIsDisplayed()
    }

    private fun pullToRefresh() {
        composeRule.onNodeWithTag("container").performTouchInput { swipeDown() }
        waitForIndicator()
    }

    private fun waitForIndicator() {
        composeRule.waitForIdle()
        composeRule.mainClock.advanceTimeBy(5_000)
        composeRule.waitForIdle()
    }

    private fun pagingFlow(
        onRefresh: suspend () -> Unit,
        onFirstLoad: suspend () -> Unit = {}
    ): Flow<PagingData<String>> {
        var loads = 0
        return Pager(PagingConfig(pageSize = 1)) {
            TestPagingSource(onLoad = { if (loads++ > 0) onRefresh() else onFirstLoad() })
        }.flow
    }

    private class TestPagingSource(private val onLoad: suspend () -> Unit) : PagingSource<Int, String>() {
        override suspend fun load(params: LoadParams<Int>): LoadResult<Int, String> {
            try {
                onLoad()
            } catch (exception: IOException) {
                return LoadResult.Error(exception)
            }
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