package com.urlaunched.android.design.ui.imageGallery

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.rememberNestedScrollInteropConnection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import me.saket.telephoto.zoomable.DoubleClickToZoomListener
import me.saket.telephoto.zoomable.ZoomSpec
import me.saket.telephoto.zoomable.ZoomableState
import me.saket.telephoto.zoomable.coil3.ZoomableAsyncImage
import me.saket.telephoto.zoomable.rememberZoomableImageState
import me.saket.telephoto.zoomable.rememberZoomableState

private const val IMAGE_DOUBLE_TAP_ZOOM_FACTOR = 4f
private const val IMAGE_ZOOM_FACTOR = 20f
private val DEFAULT_THUMBNAIL_ROW_HEIGHT: Dp = 80.dp

data class ImageGalleryStyle(
    val imageToThumbnailSpacing: Dp = ImageGalleryDimens.spacingExtraLarge,
    val thumbnailItemsSpacing: Dp = ImageGalleryDimens.zero
)

/**
 * @param onLastIndex is called when the row of thumbnails shows the last one, so only with [thumbnailItem]
 */
@Composable
fun ImageGallery(
    modifier: Modifier = Modifier,
    images: List<Any>,
    style: ImageGalleryStyle = ImageGalleryStyle(),
    onPageChange: (pageIndex: Int) -> Unit = {},
    onLastIndex: (() -> Unit)? = null,
    zoomFactor: Float = IMAGE_ZOOM_FACTOR,
    doubleTapZoomFactor: Float = IMAGE_DOUBLE_TAP_ZOOM_FACTOR,
    contentScale: ContentScale = ContentScale.Fit,
    thumbnailItem: @Composable ((index: Int, image: Any, isSelected: Boolean, onClick: () -> Unit) -> Unit)? = null,
    thumbnailRowHeight: Dp = DEFAULT_THUMBNAIL_ROW_HEIGHT,
    initialPage: Int = 0
) {
    val coroutineScope = rememberCoroutineScope()
    val pagerState = rememberPagerState(
        initialPage = initialPage,
        pageCount = { images.size }
    )
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = initialPage)

    LaunchedEffect(pagerState.currentPage) {
        listState.animateScrollToItem(pagerState.currentPage)
    }

    val nestedScrollConnection = rememberNestedScrollInteropConnection()

    Column(modifier = modifier) {
        GalleryHorizontalPager(
            pagerState = pagerState,
            images = images,
            nestedScrollConnection = nestedScrollConnection,
            zoomFactor = zoomFactor,
            doubleTapZoomFactor = doubleTapZoomFactor,
            contentScale = contentScale
        )

        thumbnailItem?.let {
            Spacer(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(style.imageToThumbnailSpacing)
            )

            LazyRow(
                state = listState,
                horizontalArrangement = Arrangement.spacedBy(style.thumbnailItemsSpacing),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(thumbnailRowHeight)
            ) {
                itemsIndexed(images) { index, image ->
                    onLastIndex?.let {
                        if (index == images.lastIndex) {
                            LaunchedEffect(Unit) {
                                onLastIndex()
                            }
                        }
                    }

                    thumbnailItem(
                        index,
                        image,
                        index == pagerState.currentPage,
                        {
                            coroutineScope.launch {
                                pagerState.animateScrollToPage(index)
                            }
                        }
                    )
                }
            }
        }
    }

    LaunchedEffect(pagerState.currentPage) {
        onPageChange(pagerState.currentPage)
    }
}

@Composable
fun ColumnScope.GalleryHorizontalPager(
    images: List<Any>,
    pagerState: PagerState,
    nestedScrollConnection: NestedScrollConnection,
    zoomFactor: Float = IMAGE_ZOOM_FACTOR,
    doubleTapZoomFactor: Float = IMAGE_DOUBLE_TAP_ZOOM_FACTOR,
    contentScale: ContentScale = ContentScale.Fit
) {
    HorizontalPager(
        state = pagerState,
        modifier = Modifier
            .weight(1f)
            .fillMaxWidth()
            .nestedScroll(nestedScrollConnection)
    ) { page ->
        val zoomableState = rememberZoomableState(
            zoomSpec = ZoomSpec(zoomFactor)
        )

        LaunchedEffect(pagerState.currentPage) {
            zoomableState.resetZoom()
        }

        GalleryPage(
            image = images[page],
            zoomableState = zoomableState,
            doubleTapZoomFactor = doubleTapZoomFactor,
            contentScale = contentScale
        )
    }
}

@Composable
private fun GalleryPage(
    image: Any,
    zoomableState: ZoomableState,
    doubleTapZoomFactor: Float = IMAGE_DOUBLE_TAP_ZOOM_FACTOR,
    contentScale: ContentScale = ContentScale.Fit
) {
    if (LocalInspectionMode.current) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF4CAF50))
        )
    } else {
        ZoomableAsyncImage(
            modifier = Modifier.fillMaxSize(),
            model = image,
            state = rememberZoomableImageState(zoomableState),
            onDoubleClick = DoubleClickToZoomListener.cycle(doubleTapZoomFactor),
            contentDescription = null,
            contentScale = contentScale
        )
    }
}