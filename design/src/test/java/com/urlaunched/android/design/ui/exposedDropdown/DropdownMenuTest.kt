package com.urlaunched.android.design.ui.exposedDropdown

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.paging.LoadState
import androidx.paging.LoadStates
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.PagingSource
import androidx.paging.PagingState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
class DropdownMenuTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `menu fades out before it is removed`() {
        var expanded by mutableStateOf(true)
        composeRule.setContent {
            BaseExposedDropdownMenu(expanded = expanded, onDismissRequest = {}, verticalDropDownMargin = 0.dp) {
                Box(modifier = Modifier.testTag("menu").size(100.dp))
            }
        }
        composeRule.onNodeWithTag("menu").assertExists()

        composeRule.mainClock.autoAdvance = false
        expanded = false
        composeRule.waitForIdle()
        composeRule.mainClock.advanceTimeBy(60)
        composeRule.onNodeWithTag("menu").assertExists()

        composeRule.mainClock.advanceTimeBy(500)
        composeRule.onNodeWithTag("menu").assertDoesNotExist()
    }

    @Test
    fun `load error of the paging menu is shown once`() {
        val messages = mutableListOf<String>()
        val notLoading = LoadState.NotLoading(endOfPaginationReached = true)
        val flow = flowOf(
            PagingData.from(
                data = emptyList<String>(),
                sourceLoadStates = LoadStates(LoadState.Error(IOException("Error")), notLoading, notLoading)
            )
        )
        composeRule.setContent {
            TestPagingMenu(flow = flow, expanded = true, showSnackbar = { messages += it })
        }
        composeRule.waitForIdle()

        assertEquals(listOf("Error"), messages)
    }

    @Test
    fun `paging menu loads again when it is opened after an error`() {
        var loads = 0
        val flow = Pager(PagingConfig(pageSize = 1)) {
            object : PagingSource<Int, String>() {
                override suspend fun load(params: LoadParams<Int>): LoadResult<Int, String> = if (loads++ == 0) {
                    LoadResult.Error(IOException("Error"))
                } else {
                    LoadResult.Page(data = listOf("item"), prevKey = null, nextKey = null)
                }

                override fun getRefreshKey(state: PagingState<Int, String>): Int? = null
            }
        }.flow
        var expanded by mutableStateOf(false)
        composeRule.setContent {
            TestPagingMenu(flow = flow, expanded = expanded, showSnackbar = {})
        }
        composeRule.waitForIdle()
        assertEquals(1, loads)

        expanded = true
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("item").assertExists()

        expanded = false
        composeRule.waitForIdle()
        expanded = true
        composeRule.waitForIdle()
        assertEquals(2, loads)
    }

    @Composable
    private fun TestPagingMenu(
        flow: Flow<PagingData<String>>,
        expanded: Boolean,
        showSnackbar: suspend (message: String) -> Unit
    ) {
        PagingDropdownMenuTextField(
            pagingDataFlow = flow,
            expanded = expanded,
            maxHeight = 200.dp,
            showSnackbar = showSnackbar,
            placeholderItem = {},
            itemKey = null,
            textField = { modifier -> Box(modifier = modifier.size(100.dp)) }
        ) { _, _, item -> Box(modifier = Modifier.testTag(item).size(20.dp)) }
    }
}