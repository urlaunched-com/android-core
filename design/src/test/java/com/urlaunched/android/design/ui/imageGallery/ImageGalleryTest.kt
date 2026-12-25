package com.urlaunched.android.design.ui.imageGallery

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ImageGalleryTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `gallery opens on the initial page`() {
        val pages = mutableListOf<Int>()
        composeRule.setContent {
            ImageGallery(
                modifier = Modifier.size(300.dp),
                images = List(20) { "image $it" },
                onPageChange = { pages += it },
                thumbnailItem = { index, _, isSelected, _ ->
                    Box(modifier = Modifier.testTag("$index $isSelected").size(80.dp))
                },
                initialPage = 12
            )
        }

        composeRule.onNodeWithTag("12 true").assertIsDisplayed()
        assertEquals(listOf(12), pages)
    }
}