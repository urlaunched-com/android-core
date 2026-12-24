package com.urlaunched.android.common.pagination

import androidx.paging.PagingSource.LoadParams
import androidx.paging.PagingSource.LoadResult
import com.google.firebase.crashlytics.FirebaseCrashlytics
import com.urlaunched.android.common.response.ErrorData
import com.urlaunched.android.common.response.Response
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkAll
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

class RemotePagingSourceTest {
    private val logs = mutableListOf<String>()

    @Before
    fun setUp() {
        val crashlytics = mockk<FirebaseCrashlytics>()
        every { crashlytics.log(any()) } answers { logs += firstArg<String>() }
        mockkStatic(FirebaseCrashlytics::class)
        every { FirebaseCrashlytics.getInstance() } returns crashlytics
    }

    @After
    fun tearDown() {
        unmockkAll()
    }

    @Test
    fun `items are not logged`() = runTest {
        load(key = null, items = listOf("first", "second"))

        assertEquals(listOf("page: 1, items: 2"), logs)
    }

    @Test
    fun `empty page is not logged`() = runTest {
        load(key = 2, items = emptyList())

        assertEquals(emptyList<String>(), logs)
    }

    @Test
    fun `full first page has only the next key`() = runTest {
        val result = load(key = null, items = listOf("first", "second"))

        assertEquals(LoadResult.Page(data = listOf("first", "second"), prevKey = null, nextKey = 2), result)
    }

    @Test
    fun `not full page is the last one`() = runTest {
        val result = load(key = 3, items = listOf("last"))

        assertEquals(LoadResult.Page(data = listOf("last"), prevKey = 2, nextKey = null), result)
    }

    @Test
    fun `error keeps its message`() = runTest {
        val source = remotePagingSource<String> { _, _ -> Response.Error(ErrorData(code = 500, message = "message")) }
        val result = source.load(refreshParams(key = null)) as LoadResult.Error

        assertEquals("message", result.throwable.message)
        assertEquals(emptyList<String>(), logs)
    }

    @Test
    fun `list opened in the middle loads back to the first page and stops there`() = runTest {
        assertEquals(listOf(3, 2, 1), pagesLoadedBack(remotePagingSource(initialPage = 3) { _, _ -> fullPage() }))
        assertEquals(listOf(1), pagesLoadedBack(remotePagingSource { _, _ -> fullPage() }))
    }

    @Test
    fun `there is no page before the zero page`() = runTest {
        assertEquals(listOf(0), pagesLoadedBack(remotePagingSource(initialPage = 0) { _, _ -> fullPage() }))
    }

    @Test
    fun `list opened in the middle can go back to the zero page`() = runTest {
        val source = remotePagingSource(initialPage = 2, firstPage = 0) { _, _ -> fullPage() }

        assertEquals(listOf(2, 1, 0), pagesLoadedBack(source))
    }

    @Test
    fun `error keeps everything the server told`() = runTest {
        val error = ErrorData(code = 422, message = "Invalid", errorKeys = listOf("name"))
        val result = remotePagingSource<String> { _, _ -> Response.Error(error) }.load(refreshParams(key = null))
        val exception = (result as LoadResult.Error).throwable as PagingException

        assertEquals(error, exception.error)
        assertEquals("Invalid", exception.message)
    }

    @Test
    fun `error without a message is not shown as null`() = runTest {
        val source = remotePagingSource<String> { _, _ -> Response.Error(ErrorData(code = 500, message = null)) }
        val result = source.load(refreshParams(key = null)) as LoadResult.Error

        assertEquals("", result.throwable.message)
    }

    private fun fullPage() = Response.Success(listOf("first", "second"))

    private suspend fun pagesLoadedBack(source: RemotePagingSource<String>): List<Int> {
        val pages = mutableListOf<Int>()
        var result = source.load(refreshParams(key = null)) as LoadResult.Page
        // The page after the loaded one tells which one it was
        pages += checkNotNull(result.nextKey) - 1

        while (result.prevKey != null && pages.size < 10) {
            val params = LoadParams.Prepend(checkNotNull(result.prevKey), loadSize = 2, placeholdersEnabled = false)
            result = source.load(params) as LoadResult.Page
            pages += checkNotNull(result.nextKey) - 1
        }

        return pages
    }

    private suspend fun load(key: Int?, items: List<String>) =
        remotePagingSource { _, _ -> Response.Success(items) }.load(refreshParams(key))

    private fun refreshParams(key: Int?) = LoadParams.Refresh(key = key, loadSize = 2, placeholdersEnabled = false)
}