package com.urlaunched.android.design.ui.progressbarcontainer

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ProgressBarContainerTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `content is covered with the same shade with and without a progress`() {
        var hasProgress by mutableStateOf(false)
        composeRule.setContent {
            if (hasProgress) {
                ProgressBarContainer(isLoading = true, progress = 0.5f, progressContent = {}) { WhiteBox() }
            } else {
                ProgressBarContainer(isLoading = true) { WhiteBox() }
            }
        }
        val shade = cornerColor()

        hasProgress = true

        assertEquals(0.35f, shade.red, 0.01f)
        assertEquals(shade, cornerColor())
    }

    private fun cornerColor(): Color = composeRule.onRoot().captureToImage().toPixelMap()[0, 0]

    @Composable
    private fun WhiteBox() = Box(modifier = Modifier.fillMaxSize().background(Color.White))
}