package com.urlaunched.android.design.ui.paging

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridItemScope
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.paging.LoadState
import androidx.paging.LoadStates
import androidx.paging.PagingData
import androidx.paging.compose.collectAsLazyPagingItems
import kotlinx.coroutines.flow.Flow

/** The paging containers behind one interface: a behavior they share is tested on each of them. */
internal enum class PagingTestContainer(val isHorizontal: Boolean = false, val isGrid: Boolean = false) {
    COLUMN {
        @Composable
        override fun Content(args: PagingTestArgs) {
            PagingColumn(
                modifier = args.modifier,
                pagingDataFlow = args.flow,
                showSnackbar = args.showSnackbar,
                placeholderItem = args.placeholder(),
                item = args.item<LazyItemScope>(),
                startItems = args.listStartItems()
            )
        }
    },
    COLUMN_ITEMS {
        @Composable
        override fun Content(args: PagingTestArgs) {
            PagingColumn(
                modifier = args.modifier,
                pagingItems = args.flow.collectAsLazyPagingItems(),
                showSnackbar = args.showSnackbar,
                placeholderItem = args.placeholder(),
                item = args.indexedItem<LazyItemScope>(),
                startItems = args.listStartItems()
            )
        }
    },
    PULL_REFRESH_COLUMN {
        @Composable
        override fun Content(args: PagingTestArgs) {
            PagingPullRefreshColumn(
                modifier = args.modifier,
                pagingDataFlow = args.flow,
                showSnackbar = args.showSnackbar,
                placeholderItem = args.placeholder(),
                item = args.item<LazyItemScope>(),
                startItems = args.listStartItems()
            )
        }
    },
    ROW(isHorizontal = true) {
        @Composable
        override fun Content(args: PagingTestArgs) {
            PagingRow(
                modifier = args.modifier,
                pagingDataFlow = args.flow,
                showSnackbar = args.showSnackbar,
                placeholderItem = args.placeholder(),
                item = args.item<LazyItemScope>(),
                startItems = args.listStartItems()
            )
        }
    },
    VERTICAL_GRID(isGrid = true) {
        @Composable
        override fun Content(args: PagingTestArgs) {
            PagingVerticalGrid(
                modifier = args.modifier,
                pagingDataFlow = args.flow,
                columns = GridCells.Fixed(2),
                showSnackbar = args.showSnackbar,
                placeholderItem = args.placeholder(),
                item = args.item<LazyGridItemScope>(),
                startItems = args.gridStartItems()
            )
        }
    },
    VERTICAL_GRID_ITEMS(isGrid = true) {
        @Composable
        override fun Content(args: PagingTestArgs) {
            PagingVerticalGrid(
                modifier = args.modifier,
                pagingItems = args.flow.collectAsLazyPagingItems(),
                columns = GridCells.Fixed(2),
                showSnackbar = args.showSnackbar,
                placeholderItem = args.placeholder(),
                item = args.indexedItem<LazyGridItemScope>(),
                startItems = args.gridStartItems()
            )
        }
    },
    PULL_REFRESH_VERTICAL_GRID(isGrid = true) {
        @Composable
        override fun Content(args: PagingTestArgs) {
            PagingPullRefreshVerticalGrid(
                modifier = args.modifier,
                pagingDataFlow = args.flow,
                columns = GridCells.Fixed(2),
                showSnackbar = args.showSnackbar,
                placeholderItem = args.placeholder(),
                item = args.item<LazyGridItemScope>(),
                startItems = args.gridStartItems()
            )
        }
    },
    HORIZONTAL_GRID(isHorizontal = true, isGrid = true) {
        @Composable
        override fun Content(args: PagingTestArgs) {
            PagingHorizontalGrid(
                modifier = args.modifier,
                pagingDataFlow = args.flow,
                rows = GridCells.Fixed(2),
                showSnackbar = args.showSnackbar,
                placeholderItem = args.placeholder(),
                item = args.item<LazyGridItemScope>(),
                startItems = args.gridStartItems()
            )
        }
    };

    @Composable
    abstract fun Content(args: PagingTestArgs)
}

internal class PagingTestArgs(
    val flow: Flow<PagingData<String>>,
    val modifier: Modifier = Modifier,
    val startItemsCount: () -> Int = { 0 },
    val showSnackbar: suspend (message: String) -> Unit = {},
    private val placeholderContent: @Composable (index: Int) -> Unit = { TestItem(tag = "placeholder $it") }
) {
    fun <S> placeholder(): @Composable S.(index: Int) -> Unit = { index -> placeholderContent(index) }

    fun <S> item(): @Composable S.(item: String) -> Unit = { item -> TestItem(tag = item) }

    fun <S> indexedItem(): @Composable S.(index: Int, itemCount: Int, item: String) -> Unit =
        { _, _, item -> TestItem(tag = item) }

    fun listStartItems(): LazyListScope.(pagingState: PagingState<String>) -> Unit = {
        items(startItemsCount()) { index -> TestItem(tag = "start item $index") }
    }

    fun gridStartItems(): LazyGridScope.(pagingState: PagingState<String>) -> Unit = {
        items(startItemsCount()) { index -> TestItem(tag = "start item $index") }
    }
}

@Composable
private fun TestItem(tag: String) {
    Box(modifier = Modifier.testTag(tag).size(20.dp))
}

internal fun pagingData(
    items: List<String> = emptyList(),
    refresh: LoadState = LoadState.NotLoading(endOfPaginationReached = false),
    append: LoadState = LoadState.NotLoading(endOfPaginationReached = true)
): PagingData<String> = PagingData.from(
    data = items,
    sourceLoadStates = LoadStates(
        refresh = refresh,
        prepend = LoadState.NotLoading(endOfPaginationReached = true),
        append = append
    )
)