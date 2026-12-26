package com.urlaunched.android.design.ui.paging

import androidx.compose.foundation.gestures.FlingBehavior
import androidx.compose.foundation.gestures.ScrollableDefaults
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridItemScope
import androidx.compose.foundation.lazy.grid.LazyGridItemSpanScope
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material.ExperimentalMaterialApi
import androidx.compose.material.pullrefresh.PullRefreshIndicator
import androidx.compose.material.pullrefresh.pullRefresh
import androidx.compose.material.pullrefresh.rememberPullRefreshState
import androidx.compose.material3.ProgressIndicatorDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.paging.PagingData
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.paging.compose.itemContentType
import androidx.paging.compose.itemKey
import kotlinx.coroutines.flow.Flow

private const val DEFAULT_PLACEHOLDER_ITEMS_NUM = 10

/**
 * @param onLoadingError is shown when a refresh fails, also in place of the items that are loaded already, until the
 * next refresh
 */
@Composable
fun <T : Any> PagingPullRefreshVerticalGrid(
    modifier: Modifier = Modifier,
    pagingDataFlow: Flow<PagingData<T>>,
    columns: GridCells,
    contentPadding: PaddingValues = PaddingValues(),
    state: LazyGridState = rememberLazyGridState(),
    reverseLayout: Boolean = false,
    verticalArrangement: Arrangement.Vertical = if (!reverseLayout) Arrangement.Top else Arrangement.Bottom,
    horizontalArrangement: Arrangement.Horizontal = Arrangement.Start,
    flingBehavior: FlingBehavior = ScrollableDefaults.flingBehavior(),
    userScrollEnabled: Boolean = true,
    placeholderItemsNum: Int = DEFAULT_PLACEHOLDER_ITEMS_NUM,
    refreshIndicatorBackgroundColor: Color = Color.White,
    refreshIndicatorContentColor: Color = Color.Black,
    defaultIndicatorTrackColor: Color = ProgressIndicatorDefaults.circularIndeterminateTrackColor,
    defaultIndicatorColor: Color = ProgressIndicatorDefaults.circularColor,
    showSnackbar: suspend (message: String) -> Unit,
    placeholderItem: @Composable LazyGridItemScope.(index: Int) -> Unit,
    item: @Composable LazyGridItemScope.(item: T) -> Unit,
    itemKey: ((item: T) -> Any)? = null,
    itemContentType: ((item: T) -> Any)? = null,
    itemSpan: ((item: T?) -> GridItemSpan)? = null,
    onLoadingError: @Composable LazyGridItemScope.(pagingState: PagingState<T>) -> Unit = {},
    startItems: (LazyGridScope.(pagingState: PagingState<T>) -> Unit)? = null,
    endItems: (LazyGridScope.(pagingState: PagingState<T>) -> Unit)? = null,
    noItemsPlaceholder: @Composable LazyGridItemScope.() -> Unit = {},
    appendIndicator: (@Composable LazyGridItemScope.() -> Unit)? = {
        DefaultPagingIndicator(
            color = defaultIndicatorColor,
            trackColor = defaultIndicatorTrackColor
        )
    },
    placeholderSpan: (LazyGridItemSpanScope.(index: Int) -> GridItemSpan)? = null,
    onRefresh: (() -> Unit)? = null,
    prependIndicator: (@Composable LazyGridItemScope.() -> Unit)? = appendIndicator
) {
    PagingPullRefreshVerticalGrid(
        modifier = modifier,
        pagingDataFlow = pagingDataFlow,
        columns = columns,
        contentPadding = contentPadding,
        state = state,
        reverseLayout = reverseLayout,
        verticalArrangement = verticalArrangement,
        horizontalArrangement = horizontalArrangement,
        flingBehavior = flingBehavior,
        userScrollEnabled = userScrollEnabled,
        placeholderItemsNum = placeholderItemsNum,
        refreshIndicatorBackgroundColor = refreshIndicatorBackgroundColor,
        refreshIndicatorContentColor = refreshIndicatorContentColor,
        defaultIndicatorTrackColor = defaultIndicatorTrackColor,
        defaultIndicatorColor = defaultIndicatorColor,
        showSnackbar = showSnackbar,
        itemKey = itemKey,
        itemContentType = itemContentType,
        itemSpan = itemSpan,
        placeholderItem = placeholderItem,
        startItems = startItems,
        noItemsPlaceholder = noItemsPlaceholder,
        placeholderSpan = placeholderSpan,
        onRefresh = onRefresh,
        prependIndicator = prependIndicator,
        appendIndicator = appendIndicator,
        endItems = endItems,
        onLoadingError = onLoadingError,
        item = { _, _, itemModel ->
            item(itemModel)
        }
    )
}

/**
 * @param onLoadingError is shown when a refresh fails, also in place of the items that are loaded already, until the
 * next refresh
 */
@Composable
fun <T : Any> PagingPullRefreshVerticalGrid(
    modifier: Modifier = Modifier,
    pagingDataFlow: Flow<PagingData<T>>,
    columns: GridCells,
    contentPadding: PaddingValues = PaddingValues(),
    state: LazyGridState = rememberLazyGridState(),
    reverseLayout: Boolean = false,
    verticalArrangement: Arrangement.Vertical = if (!reverseLayout) Arrangement.Top else Arrangement.Bottom,
    horizontalArrangement: Arrangement.Horizontal = Arrangement.Start,
    flingBehavior: FlingBehavior = ScrollableDefaults.flingBehavior(),
    userScrollEnabled: Boolean = true,
    placeholderItemsNum: Int = DEFAULT_PLACEHOLDER_ITEMS_NUM,
    refreshIndicatorBackgroundColor: Color = Color.White,
    refreshIndicatorContentColor: Color = Color.Black,
    defaultIndicatorTrackColor: Color = ProgressIndicatorDefaults.circularIndeterminateTrackColor,
    defaultIndicatorColor: Color = ProgressIndicatorDefaults.circularColor,
    showSnackbar: suspend (message: String) -> Unit,
    placeholderItem: @Composable LazyGridItemScope.(index: Int) -> Unit,
    item: @Composable LazyGridItemScope.(index: Int, itemCount: Int, item: T) -> Unit,
    itemKey: ((item: T) -> Any)? = null,
    itemContentType: ((item: T) -> Any)? = null,
    itemSpan: ((item: T?) -> GridItemSpan)? = null,
    startItems: (LazyGridScope.(pagingState: PagingState<T>) -> Unit)? = null,
    endItems: (LazyGridScope.(pagingState: PagingState<T>) -> Unit)? = null,
    noItemsPlaceholder: @Composable LazyGridItemScope.() -> Unit = {},
    onLoadingError: @Composable LazyGridItemScope.(pagingState: PagingState<T>) -> Unit = {},
    appendIndicator: (@Composable LazyGridItemScope.() -> Unit)? = {
        DefaultPagingIndicator(
            color = defaultIndicatorColor,
            trackColor = defaultIndicatorTrackColor
        )
    },
    placeholderSpan: (LazyGridItemSpanScope.(index: Int) -> GridItemSpan)? = null,
    onRefresh: (() -> Unit)? = null,
    prependIndicator: (@Composable LazyGridItemScope.() -> Unit)? = appendIndicator
) {
    val pagingItems = pagingDataFlow.collectAsLazyPagingItems()

    PagingPullRefreshVerticalGrid(
        modifier = modifier,
        pagingItems = pagingItems,
        columns = columns,
        contentPadding = contentPadding,
        state = state,
        reverseLayout = reverseLayout,
        verticalArrangement = verticalArrangement,
        horizontalArrangement = horizontalArrangement,
        flingBehavior = flingBehavior,
        userScrollEnabled = userScrollEnabled,
        placeholderItemsNum = placeholderItemsNum,
        refreshIndicatorBackgroundColor = refreshIndicatorBackgroundColor,
        refreshIndicatorContentColor = refreshIndicatorContentColor,
        defaultIndicatorTrackColor = defaultIndicatorTrackColor,
        defaultIndicatorColor = defaultIndicatorColor,
        showSnackbar = showSnackbar,
        itemKey = itemKey,
        itemContentType = itemContentType,
        itemSpan = itemSpan,
        placeholderItem = placeholderItem,
        startItems = startItems,
        noItemsPlaceholder = noItemsPlaceholder,
        placeholderSpan = placeholderSpan,
        onRefresh = onRefresh,
        prependIndicator = prependIndicator,
        appendIndicator = appendIndicator,
        endItems = endItems,
        onLoadingError = onLoadingError,
        item = item
    )
}

/**
 * @param onLoadingError is shown when a refresh fails, also in place of the items that are loaded already, until the
 * next refresh
 */
@OptIn(ExperimentalMaterialApi::class)
@Composable
fun <T : Any> PagingPullRefreshVerticalGrid(
    modifier: Modifier = Modifier,
    pagingItems: LazyPagingItems<T>,
    columns: GridCells,
    contentPadding: PaddingValues = PaddingValues(),
    state: LazyGridState = rememberLazyGridState(),
    reverseLayout: Boolean = false,
    verticalArrangement: Arrangement.Vertical = if (!reverseLayout) Arrangement.Top else Arrangement.Bottom,
    horizontalArrangement: Arrangement.Horizontal = Arrangement.Start,
    flingBehavior: FlingBehavior = ScrollableDefaults.flingBehavior(),
    userScrollEnabled: Boolean = true,
    placeholderItemsNum: Int = DEFAULT_PLACEHOLDER_ITEMS_NUM,
    refreshIndicatorBackgroundColor: Color = Color.White,
    refreshIndicatorContentColor: Color = Color.Black,
    defaultIndicatorTrackColor: Color = ProgressIndicatorDefaults.circularIndeterminateTrackColor,
    defaultIndicatorColor: Color = ProgressIndicatorDefaults.circularColor,
    showSnackbar: suspend (message: String) -> Unit,
    placeholderItem: @Composable LazyGridItemScope.(index: Int) -> Unit,
    item: @Composable LazyGridItemScope.(index: Int, itemCount: Int, item: T) -> Unit,
    itemKey: ((item: T) -> Any)? = null,
    itemContentType: ((item: T) -> Any)? = null,
    itemSpan: ((item: T?) -> GridItemSpan)? = null,
    startItems: (LazyGridScope.(pagingState: PagingState<T>) -> Unit)? = null,
    endItems: (LazyGridScope.(pagingState: PagingState<T>) -> Unit)? = null,
    noItemsPlaceholder: @Composable LazyGridItemScope.() -> Unit = {},
    onLoadingError: @Composable LazyGridItemScope.(pagingState: PagingState<T>) -> Unit = {},
    appendIndicator: (@Composable LazyGridItemScope.() -> Unit)? = {
        DefaultPagingIndicator(
            color = defaultIndicatorColor,
            trackColor = defaultIndicatorTrackColor
        )
    },
    placeholderSpan: (LazyGridItemSpanScope.(index: Int) -> GridItemSpan)? = null,
    onRefresh: (() -> Unit)? = null,
    prependIndicator: (@Composable LazyGridItemScope.() -> Unit)? = appendIndicator
) {
    PagingContainer(
        pagingItems = pagingItems,
        showSnackbar = showSnackbar
    ) { pagingState ->
        var isUserInitiatedRefresh by remember { mutableStateOf(false) }

        val pullRefreshState = rememberPullRefreshState(
            onRefresh = {
                isUserInitiatedRefresh = true
                pagingState.pagingItems.refresh()
                onRefresh?.invoke()
            },
            refreshing = isUserInitiatedRefresh
        )

        LaunchedEffect(isUserInitiatedRefresh, pagingState.pagingItems) {
            if (isUserInitiatedRefresh) {
                pagingState.pagingItems.awaitRefresh()
                isUserInitiatedRefresh = false
            }
        }

        Box(modifier = modifier) {
            LazyVerticalGrid(
                modifier = Modifier
                    .matchParentSize()
                    .pullRefresh(state = pullRefreshState),
                columns = columns,
                contentPadding = contentPadding,
                state = if (pagingState.isLoading) rememberLazyGridState() else state,
                reverseLayout = reverseLayout,
                verticalArrangement = verticalArrangement,
                horizontalArrangement = horizontalArrangement,
                flingBehavior = flingBehavior,
                userScrollEnabled = userScrollEnabled && !pagingState.isLoading
            ) {
                startItems?.invoke(this, pagingState)

                when {
                    pagingState.isNoItems -> {
                        item(key = PagingItemKeys.NO_ITEMS, span = { GridItemSpan(maxLineSpan) }) {
                            noItemsPlaceholder()
                        }
                    }

                    pagingState.isLoading -> {
                        items(
                            count = placeholderItemsNum,
                            key = PagingItemKeys::placeholder,
                            span = placeholderSpan
                        ) { index ->
                            placeholderItem(index)
                        }
                    }

                    pagingState.isLoadingError -> {
                        item(key = PagingItemKeys.ERROR, span = { GridItemSpan(maxLineSpan) }) {
                            onLoadingError(pagingState)
                        }
                    }

                    else -> {
                        if (pagingState.isPrependLoading && prependIndicator != null) {
                            item(key = PagingItemKeys.PREPEND, span = { GridItemSpan(maxLineSpan) }) {
                                prependIndicator()
                            }
                        }

                        items(
                            count = pagingState.pagingItems.itemCount,
                            key = itemKey?.let {
                                pagingState.pagingItems.itemKey(itemKey)
                            },
                            contentType = pagingState.pagingItems.itemContentType(itemContentType),
                            span = itemSpan?.let {
                                { index ->
                                    itemSpan(pagingState.pagingItems[index])
                                }
                            }
                        ) { index ->
                            pagingState.pagingItems[index]?.let { item ->
                                item(index, pagingState.pagingItems.itemCount, item)
                            } ?: run {
                                placeholderItem(index)
                            }
                        }

                        if (pagingState.isAppendLoading && appendIndicator != null) {
                            item(key = PagingItemKeys.APPEND, span = { GridItemSpan(maxLineSpan) }) {
                                appendIndicator()
                            }
                        }
                    }
                }

                endItems?.invoke(this, pagingState)
            }

            PullRefreshIndicator(
                modifier = Modifier.align(Alignment.TopCenter),
                refreshing = isUserInitiatedRefresh,
                state = pullRefreshState,
                backgroundColor = refreshIndicatorBackgroundColor,
                contentColor = refreshIndicatorContentColor
            )
        }

        LaunchedEffect(
            state.canScrollForward,
            pagingState.isAppendError,
            state.isScrollInProgress
        ) {
            if (!state.canScrollForward && pagingState.isAppendError && state.isScrollInProgress) pagingState.pagingItems.retry()
        }
    }
}