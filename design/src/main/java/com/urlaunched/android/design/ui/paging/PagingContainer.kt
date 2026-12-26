package com.urlaunched.android.design.ui.paging

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.paging.LoadState
import androidx.paging.PagingData
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.collectAsLazyPagingItems
import kotlinx.coroutines.flow.Flow

/**
 * @param showSnackbar gets the message of each refresh and append error, an empty one if the error has no message
 */
@Composable
fun <T : Any> PagingContainer(
    pagingDataFlow: Flow<PagingData<T>>,
    showSnackbar: suspend (message: String) -> Unit,
    pagingContent: @Composable (pagingState: PagingState<T>) -> Unit
) {
    val pagingItems = pagingDataFlow.collectAsLazyPagingItems()

    PagingContainer(
        pagingItems = pagingItems,
        showSnackbar = showSnackbar,
        pagingContent = pagingContent
    )
}

/**
 * @param showSnackbar gets the message of each refresh and append error, an empty one if the error has no message
 */
@Composable
fun <T : Any> PagingContainer(
    pagingItems: LazyPagingItems<T>,
    showSnackbar: suspend (message: String) -> Unit,
    pagingContent: @Composable (pagingState: PagingState<T>) -> Unit
) {
    val isLoadingError by remember(pagingItems) {
        derivedStateOf {
            pagingItems.loadState.refresh is LoadState.Error
        }
    }

    val isLoading by remember(pagingItems) {
        derivedStateOf {
            pagingItems.loadState.refresh is LoadState.Loading && pagingItems.itemSnapshotList.isEmpty()
        }
    }
    val isPrependLoading by remember(pagingItems) {
        derivedStateOf {
            pagingItems.loadState.prepend is LoadState.Loading
        }
    }
    val isAppendLoading by remember(pagingItems) {
        derivedStateOf {
            pagingItems.loadState.append is LoadState.Loading
        }
    }
    val isAppendError by remember(pagingItems) {
        derivedStateOf {
            pagingItems.loadState.append is LoadState.Error
        }
    }

    val actualNoItems by remember(pagingItems) {
        derivedStateOf {
            pagingItems.loadState.refresh is LoadState.NotLoading && pagingItems.loadState.append.endOfPaginationReached && pagingItems.itemSnapshotList.isEmpty()
        }
    }

    val loadState = pagingItems.loadState
    var isNoItems by remember { mutableStateOf(actualNoItems) }

    LaunchedEffect(
        loadState.refresh,
        pagingItems.itemSnapshotList.isEmpty(),
        loadState.append.endOfPaginationReached
    ) {
        if (loadState.refresh is LoadState.NotLoading && loadState.append.endOfPaginationReached && pagingItems.itemSnapshotList.isEmpty()) {
            isNoItems = true
        } else if (pagingItems.itemSnapshotList.isNotEmpty()) {
            isNoItems = false
        }
    }

    val refreshError = loadState.refresh as? LoadState.Error
    LaunchedEffect(refreshError) {
        refreshError?.let { showSnackbar(it.error.message.orEmpty()) }
    }

    val appendError = loadState.append as? LoadState.Error
    LaunchedEffect(appendError) {
        appendError?.let { showSnackbar(it.error.message.orEmpty()) }
    }

    pagingContent(
        PagingState(
            pagingItems = pagingItems,
            isLoading = isLoading,
            isAppendError = isAppendError,
            isPrependLoading = isPrependLoading,
            isAppendLoading = isAppendLoading,
            isLoadingError = isLoadingError,
            isNoItems = if (LocalInspectionMode.current) actualNoItems else isNoItems
        )
    )
}