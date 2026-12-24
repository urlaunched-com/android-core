package com.urlaunched.android.design.ui.exposedDropdown

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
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
import androidx.paging.PagingData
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
            PagingDropdownMenuTextField(
                pagingDataFlow = flow,
                expanded = true,
                maxHeight = 200.dp,
                showSnackbar = { messages += it },
                placeholderItem = {},
                itemKey = null,
                textField = { modifier -> Box(modifier = modifier.size(100.dp)) }
            ) { _, _, _ -> }
        }
        composeRule.waitForIdle()

        assertEquals(listOf("Error"), messages)
    }
}