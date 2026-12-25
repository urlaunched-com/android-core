package com.urlaunched.android.design.ui.image

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntSize
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.ImageLoader
import coil3.compose.AsyncImagePainter
import coil3.compose.SubcomposeAsyncImage
import coil3.compose.SubcomposeAsyncImageContent
import coil3.imageLoader
import coil3.request.NullRequestDataException
import coil3.request.SuccessResult
import com.urlaunched.android.cdn.models.presentation.image.CdnImage2PresentationModel
import com.urlaunched.android.cdn.models.presentation.image.CdnImagePresentationModel
import com.urlaunched.android.cdn.models.presentation.image.transform.Edits
import com.urlaunched.android.cdn.models.presentation.image.transform.Resize
import com.urlaunched.android.cdn.models.presentation.image.transform.ResizeMode
import com.urlaunched.android.cdn.models.presentation.utils.SensitiveApi

object UrlImageDefaults {
    /** Larger than the screen of a phone or a tablet, and still drawn as one texture by old devices. */
    val MaxCdnImageSize = IntSize(width = 4096, height = 4096)
}

/**
 * @param maxCdnImageSize the largest size in pixels that is requested from the CDN for a CDN model; a larger view gets an
 * image of the same ratio within this size
 * @param onError is called when the image is not loaded, also for a null [model]
 */
@Composable
fun UrlImage(
    modifier: Modifier = Modifier,
    model: Any?,
    placeholder: @Composable () -> Unit = {},
    errorPlaceholder: @Composable () -> Unit = placeholder,
    scale: ContentScale = ContentScale.Crop,
    cdnScale: ContentScale = scale,
    alignment: Alignment = Alignment.Center,
    colorFilter: ColorFilter? = null,
    contentDescription: String? = null,
    fixedImageSize: DpSize? = null,
    alpha: Float = 1f,
    imageLoader: ImageLoader = LocalContext.current.imageLoader,
    cdnScaleFactor: Float = 1f,
    onSuccess: (result: SuccessResult) -> Unit = {},
    maxCdnImageSize: IntSize = UrlImageDefaults.MaxCdnImageSize,
    onError: () -> Unit = {}
) {
    val density = LocalDensity.current
    var imageSize by remember(fixedImageSize) {
        mutableStateOf(
            fixedImageSize?.let { size ->
                with(density) {
                    IntSize(size.width.roundToPx(), size.height.roundToPx())
                }
            } ?: IntSize.Zero
        )
    }

    val link by remember(model, imageSize, cdnScaleFactor, cdnScale, maxCdnImageSize) {
        derivedStateOf {
            when (model) {
                is CdnImagePresentationModel.Public -> {
                    if (imageSize != IntSize.Zero) {
                        if (cdnScale != ContentScale.None) {
                            model.resizedLink(
                                edits = Edits(
                                    resize = getResizeMode(
                                        scale = cdnScale,
                                        imageSize = imageSize,
                                        cdnScaleFactor = cdnScaleFactor.coerceAtLeast(MIN_CDN_SCALE_FACTOR),
                                        maxImageSize = maxCdnImageSize
                                    )
                                )
                            )
                        } else {
                            @OptIn(SensitiveApi::class)
                            model.originalLink()
                        }
                    } else {
                        null
                    }
                }

                is CdnImage2PresentationModel -> {
                    if (imageSize != IntSize.Zero) {
                        if (cdnScale != ContentScale.None) {
                            val cdnImageSize = imageSize.toCdnImageSize(
                                scaleFactor = cdnScaleFactor.coerceAtLeast(MIN_CDN_SCALE_FACTOR),
                                maxSize = maxCdnImageSize
                            )
                            model.resizedLink(
                                widthPx = cdnImageSize.width,
                                heightPx = cdnImageSize.height
                            )
                        } else {
                            @OptIn(SensitiveApi::class)
                            model.originalLink()
                        }
                    } else {
                        null
                    }
                }

                else -> model
            }
        }
    }

    SubcomposeAsyncImage(
        modifier = modifier.then(
            if (fixedImageSize == null) {
                Modifier.onSizeChanged { size ->
                    imageSize = size
                }
            } else {
                Modifier
            }
        ),
        contentScale = scale,
        contentDescription = contentDescription,
        alignment = alignment,
        colorFilter = colorFilter,
        model = link,
        alpha = alpha,
        imageLoader = imageLoader
    ) {
        val state by painter.state.collectAsStateWithLifecycle()
        val isError = state.isError(model)

        LaunchedEffect(state) {
            when (state) {
                is AsyncImagePainter.State.Success -> {
                    (state as? AsyncImagePainter.State.Success)?.result?.let(onSuccess)
                }

                is AsyncImagePainter.State.Error -> {
                    if (isError) onError()
                }

                else -> {
                    // Do nothing
                }
            }
        }

        when {
            LocalInspectionMode.current -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0xFF4CAF50))
                )
            }

            isError -> {
                errorPlaceholder()
            }

            state is AsyncImagePainter.State.Loading || state is AsyncImagePainter.State.Error -> {
                placeholder()
            }

            else -> {
                SubcomposeAsyncImageContent()
            }
        }
    }
}

private const val MIN_CDN_SCALE_FACTOR = 0.1f

// A CDN model has no link until the image is measured: Coil reports the missing link as an error, it is still loading
private fun AsyncImagePainter.State.isError(model: Any?) = this is AsyncImagePainter.State.Error &&
    (model == null || result.throwable !is NullRequestDataException)

private fun getResizeMode(
    scale: ContentScale,
    imageSize: IntSize,
    cdnScaleFactor: Float,
    maxImageSize: IntSize
): Resize {
    val isWidthRequested = scale != ContentScale.FillHeight
    val isHeightRequested = scale != ContentScale.FillWidth
    // A side that is not requested does not limit the other one
    val cdnImageSize = imageSize.toCdnImageSize(
        scaleFactor = cdnScaleFactor,
        maxSize = IntSize(
            width = if (isWidthRequested) maxImageSize.width else Int.MAX_VALUE,
            height = if (isHeightRequested) maxImageSize.height else Int.MAX_VALUE
        )
    )

    return Resize(
        width = if (isWidthRequested) cdnImageSize.width else null,
        height = if (isHeightRequested) cdnImageSize.height else null,
        resizeMode = scale.toResizeMode()
    )
}

private fun ContentScale.toResizeMode() = when (this) {
    ContentScale.Inside -> {
        ResizeMode.INSIDE
    }

    ContentScale.Fit -> {
        ResizeMode.INSIDE
    }

    ContentScale.FillBounds -> {
        ResizeMode.FILL
    }

    ContentScale.None -> {
        null
    }

    else -> {
        ResizeMode.COVER
    }
}