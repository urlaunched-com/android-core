package com.urlaunched.android.design.ui.image

import androidx.compose.ui.unit.IntSize
import kotlin.math.roundToInt

/**
 * The size to request from the CDN: the size of the view multiplied by [scaleFactor], made smaller with the same ratio
 * when a side is over [maxSize].
 */
internal fun IntSize.toCdnImageSize(scaleFactor: Float, maxSize: IntSize): IntSize {
    val scaledWidth = width * scaleFactor
    val scaledHeight = height * scaleFactor
    val limitFactor = minOf(1f, maxSize.width / scaledWidth, maxSize.height / scaledHeight)

    if (limitFactor == 1f) return IntSize(scaledWidth.roundToInt(), scaledHeight.roundToInt())

    return IntSize(
        // A very long image must not lose its short side
        width = (scaledWidth * limitFactor).roundToInt().coerceAtLeast(1),
        height = (scaledHeight * limitFactor).roundToInt().coerceAtLeast(1)
    )
}