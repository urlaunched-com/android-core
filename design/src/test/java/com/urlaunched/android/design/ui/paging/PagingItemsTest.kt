package com.urlaunched.android.design.ui.paging

import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasProgressBarRangeInfo
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import androidx.paging.LoadState
import kotlinx.coroutines.flow.flowOf
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner

@RunWith(ParameterizedRobolectricTestRunner::class)
internal class PagingItemsTest(private val container: PagingTestContainer) {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `append indicator keeps its size and is centered`() {
        val flow = flowOf(pagingData(items = listOf("item"), append = LoadState.Loading))
        composeRule.setContent {
            container.Content(PagingTestArgs(flow = flow, modifier = Modifier.size(300.dp)))
        }

        val indicator = composeRule
            .onNode(hasProgressBarRangeInfo(ProgressBarRangeInfo.Indeterminate))
            .getUnclippedBoundsInRoot()
        assertEquals(40.dp, indicator.width)
        assertEquals(40.dp, indicator.height)
        when {
            // The vertical alignment of a row belongs to the app
            container == PagingTestContainer.ROW -> assertEquals(0.dp, indicator.top)
            container.isHorizontal -> assertEquals(130.dp, indicator.top)
            else -> assertEquals(130.dp, indicator.left)
        }
    }

    @Test
    fun `placeholder keeps its state when a start item appears`() {
        var startItemsCount by mutableIntStateOf(0)
        var placeholdersCreated = 0
        val flow = flowOf(pagingData(refresh = LoadState.Loading))
        composeRule.setContent {
            container.Content(
                PagingTestArgs(
                    flow = flow,
                    modifier = Modifier.size(300.dp),
                    startItemsCount = { startItemsCount },
                    placeholderContent = { index ->
                        val created = remember { placeholdersCreated++ }
                        BasicText(text = "$index created as $created")
                    }
                )
            )
        }
        composeRule.onNodeWithText("0 created as 0").assertIsDisplayed()

        startItemsCount = 1

        composeRule.onNodeWithText("0 created as 0").assertIsDisplayed()
    }

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun containers(): List<Array<Any>> = PagingTestContainer.entries.map { arrayOf(it) }
    }
}