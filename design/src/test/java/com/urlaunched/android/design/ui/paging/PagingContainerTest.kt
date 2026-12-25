package com.urlaunched.android.design.ui.paging

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.paging.LoadState
import androidx.paging.PagingData
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
class PagingContainerTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val messages = mutableListOf<String>()

    @Test
    fun `message of a load error is shown`() {
        setContainer(MutableStateFlow(pagingData(refresh = LoadState.Error(IOException("No connection")))))

        assertEquals(listOf("No connection"), messages)
    }

    @Test
    fun `error without a message gives an empty message`() {
        setContainer(MutableStateFlow(pagingData(refresh = LoadState.Error(IOException()))))

        assertEquals(listOf(""), messages)
    }

    @Test
    fun `each append error is shown`() {
        val flow = MutableStateFlow(
            pagingData(items = listOf("item"), append = LoadState.Error(IOException("First")))
        )
        setContainer(flow)

        flow.value = pagingData(items = listOf("item"), append = LoadState.Error(IOException("Second")))
        composeRule.waitForIdle()

        assertEquals(listOf("First", "Second"), messages)
    }

    private fun setContainer(flow: MutableStateFlow<PagingData<String>>) {
        composeRule.setContent {
            PagingContainer(pagingDataFlow = flow, showSnackbar = { messages += it }) {}
        }
        composeRule.waitForIdle()
    }
}