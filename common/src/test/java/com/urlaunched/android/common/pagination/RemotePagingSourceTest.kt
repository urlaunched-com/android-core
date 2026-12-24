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

    private suspend fun load(key: Int?, items: List<String>) =
        remotePagingSource { _, _ -> Response.Success(items) }.load(refreshParams(key))

    private fun refreshParams(key: Int?) = LoadParams.Refresh(key = key, loadSize = 2, placeholdersEnabled = false)
}