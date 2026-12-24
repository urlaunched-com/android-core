package com.urlaunched.android.common.pagination

import androidx.paging.PagingSource
import androidx.paging.PagingState
import com.google.firebase.Firebase
import com.google.firebase.crashlytics.crashlytics
import com.urlaunched.android.common.response.ErrorData
import com.urlaunched.android.common.response.Response

/**
 * @param initialPage the page to open the list at, [firstPage] when it is null. The pages before it are loaded when the
 * list is scrolled back.
 * @param firstPage the number of the first page of the server, there are no pages before it.
 */
fun <T : Any> remotePagingSource(
    initialPage: Int? = null,
    refreshKey: (state: PagingState<Int, T>) -> Int? = { null },
    firstPage: Int = 1,
    loadItems: suspend (page: Int, pageSize: Int) -> Response<List<T>>
) = RemotePagingSource(
    refreshKey = refreshKey,
    loadItems = loadItems,
    initialPage = initialPage ?: firstPage,
    // A list that starts at the page 0 needs no firstPage
    firstPage = minOf(firstPage, initialPage ?: firstPage)
)

class RemotePagingSource<T : Any> internal constructor(
    private val initialPage: Int,
    private val firstPage: Int,
    private val refreshKey: (state: PagingState<Int, T>) -> Int?,
    private val loadItems: suspend (page: Int, pageSize: Int) -> Response<List<T>>
) : PagingSource<Int, T>() {
    override fun getRefreshKey(state: PagingState<Int, T>): Int? = refreshKey(state)

    override suspend fun load(params: LoadParams<Int>): LoadResult<Int, T> {
        val page = params.key ?: initialPage

        return handleResponse(
            response = {
                loadItems(page, params.loadSize)
            },
            success = { list ->
                val isEndOfPagination = list.size < params.loadSize

                if (list.isNotEmpty()) {
                    Firebase.crashlytics.log("page: $page, items: ${list.size}")
                }

                LoadResult.Page(
                    data = list,
                    prevKey = if (page <= firstPage) null else page - 1,
                    nextKey = if (isEndOfPagination) null else page + 1
                )
            },
            error = { error ->
                LoadResult.Error(PagingException(error))
            }
        )
    }

    private suspend fun handleResponse(
        response: suspend () -> Response<List<T>>,
        success: suspend (data: List<T>) -> LoadResult<Int, T>,
        error: suspend (error: ErrorData) -> LoadResult<Int, T>
    ): LoadResult<Int, T> = when (val result = response()) {
        is Response.Success -> {
            success(result.data)
        }

        is Response.Error -> {
            error(result.error)
        }
    }
}