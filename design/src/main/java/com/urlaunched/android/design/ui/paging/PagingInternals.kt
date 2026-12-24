package com.urlaunched.android.design.ui.paging

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.paging.LoadState
import androidx.paging.compose.LazyPagingItems
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first

private const val MIN_REFRESH_INDICATOR_TIME_MS = 1000L

/** The box takes the size that a list or a grid gives to its item, so that the indicator is not stretched to it. */
@Composable
internal fun DefaultPagingIndicator(color: Color, trackColor: Color) {
    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center
    ) {
        CircularProgressIndicator(
            color = color,
            trackColor = trackColor
        )
    }
}

/** Returns when the refresh is over, but not before the pull-to-refresh indicator had time to be seen. */
internal suspend fun LazyPagingItems<*>.awaitRefresh() {
    delay(MIN_REFRESH_INDICATOR_TIME_MS)
    snapshotFlow { loadState.refresh }.first { it !is LoadState.Loading }
}