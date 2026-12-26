package com.urlaunched.android.design.ui.modifiers

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class RtlRotationTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `content stays as it is from left to right`() {
        val image = captureHalves(LayoutDirection.Ltr)

        assertEquals(android.graphics.Color.RED, image.getPixel(5, 20))
        assertEquals(android.graphics.Color.BLUE, image.getPixel(35, 20))
    }

    @Test
    fun `content is turned around from right to left`() {
        val image = captureHalves(LayoutDirection.Rtl)

        assertEquals(android.graphics.Color.BLUE, image.getPixel(5, 20))
        assertEquals(android.graphics.Color.RED, image.getPixel(35, 20))
    }

    private fun captureHalves(layoutDirection: LayoutDirection): Bitmap {
        val halves = Brush.horizontalGradient(0.5f to Color.Red, 0.5f to Color.Blue)
        lateinit var view: View
        composeRule.setContent {
            view = LocalView.current
            CompositionLocalProvider(LocalLayoutDirection provides layoutDirection) {
                Box(
                    modifier = Modifier
                        .rtlRotation()
                        .size(40.dp)
                        .background(halves)
                )
            }
        }

        return composeRule.runOnIdle {
            Bitmap.createBitmap(40, 40, Bitmap.Config.ARGB_8888).also { view.draw(Canvas(it)) }
        }
    }
}