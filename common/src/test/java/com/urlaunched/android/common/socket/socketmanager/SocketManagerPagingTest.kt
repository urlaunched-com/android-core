package com.urlaunched.android.common.socket.socketmanager

import android.util.Log
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.PagingDataEvent
import androidx.paging.PagingDataPresenter
import androidx.paging.PagingSource
import androidx.paging.PagingState
import io.mockk.every
import io.mockk.mockkStatic
import io.mockk.unmockkAll
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.plus
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.coroutines.CoroutineContext

@OptIn(ExperimentalCoroutinesApi::class)
class SocketManagerPagingTest {
    private var remoteItems = listOf(Item(2), Item(1))

    @Before
    fun setUp() {
        mockkStatic(Log::class)
        every { Log.isLoggable(any(), any()) } returns false
    }

    @After
    fun tearDown() {
        unmockkAll()
    }

    @Test
    fun `loaded items are shown with socket events on top of them`() = runTest {
        val socketManager = createSocketManager()
        val shownItems = present(socketManager.getFlow())
        assertEquals(listOf(Item(2), Item(1)), shownItems())

        socketManager.handleSocketAction(id = 3, data = New(Item(3)))
        socketManager.handleSocketAction(id = 4, data = New(Item(4)))
        assertEquals(listOf(Item(4), Item(3), Item(2), Item(1)), shownItems())

        socketManager.handleSocketAction(id = 3, data = Updated(Item(3, "updated")))
        socketManager.handleSocketAction(id = 1, data = Updated(Item(1, "updated")))
        assertEquals(listOf(Item(4), Item(3, "updated"), Item(2), Item(1, "updated")), shownItems())

        socketManager.handleSocketAction(id = 3, data = Delete(Item(3)))
        socketManager.handleSocketAction(id = 2, data = Delete(Item(2)))
        assertEquals(listOf(Item(4), Item(1, "updated")), shownItems())

        socketManager.cancelDelete(id = 2)
        assertEquals(listOf(Item(4), Item(2), Item(1, "updated")), shownItems())
    }

    @Test
    fun `reload clears the socket events`() = runTest {
        val socketManager = createSocketManager()
        val shownItems = present(socketManager.getFlow())
        shownItems()
        socketManager.handleSocketAction(id = 3, data = New(Item(3)))
        socketManager.update(id = 2, data = Item(2, "updated"))
        socketManager.delete(id = 1, data = Item(1))
        assertEquals(listOf(Item(3), Item(2, "updated")), shownItems())

        socketManager.refresh()

        assertEquals(listOf(Item(2), Item(1)), shownItems())
    }

    @Test
    fun `list does not change until the reload has finished`() {
        val dispatchers = listOf<(TestCoroutineScheduler) -> CoroutineDispatcher>(
            { StandardTestDispatcher(it) },
            // Runs in place like Dispatchers.Main.immediate
            { UnconfinedTestDispatcher(it) }
        )

        dispatchers.forEach { scopeDispatcher ->
            dispatchers.forEach { screenDispatcher -> checkListDuringReload(scopeDispatcher, screenDispatcher) }
        }
    }

    private fun checkListDuringReload(
        scopeDispatcher: (TestCoroutineScheduler) -> CoroutineDispatcher,
        screenDispatcher: (TestCoroutineScheduler) -> CoroutineDispatcher
    ) = runTest {
        remoteItems = listOf(Item(2), Item(1))
        val socketManager = createSocketManager(
            loadTime = LOAD_TIME,
            scope = backgroundScope + scopeDispatcher(testScheduler)
        )
        val presenter = TestPresenter<Item>(screenDispatcher(testScheduler))
        backgroundScope.launch(screenDispatcher(testScheduler)) {
            socketManager.getFlow().collectLatest(presenter::collectFrom)
        }
        advanceTimeBy(2 * LOAD_TIME)
        socketManager.handleSocketAction(id = 3, data = New(Item(3)))
        socketManager.delete(id = 1, data = Item(1))
        runCurrent()
        assertEquals(listOf(Item(3), Item(2)), presenter.shownLists.last())
        presenter.shownLists.clear()

        remoteItems = listOf(Item(4), Item(3), Item(2))
        socketManager.refresh()
        advanceTimeBy(2 * LOAD_TIME)

        assertEquals(remoteItems, presenter.shownLists.last())
        assertEquals(
            emptyList<List<Item>>(),
            presenter.shownLists.filter { it != remoteItems && it != listOf(Item(3), Item(2)) }
        )
    }

    @Test
    fun `item that is both a new event and in a loaded page is shown once`() = runTest {
        val socketManager = createSocketManager()
        val shownItems = present(socketManager.getFlow())
        shownItems()

        socketManager.handleSocketAction(id = 1, data = New(Item(1, "new")))

        assertEquals(listOf(Item(1, "new"), Item(2)), shownItems())
    }

    @Test
    fun `new event shows a deleted item again without its old update`() = runTest {
        val socketManager = createSocketManager()
        val shownItems = present(socketManager.getFlow())
        shownItems()
        socketManager.update(id = 2, data = Item(2, "updated"))
        socketManager.delete(id = 2, data = Item(2))
        assertEquals(listOf(Item(1)), shownItems())

        socketManager.mapHandleSocketAction(id = 2, data = New(Item(2, "new")))

        assertEquals(listOf(Item(2, "new"), Item(1)), shownItems())
    }

    @Test
    fun `items of the same day in different years are separated`() = runTest {
        val socketManager = createSocketManager()
        val lastYear = ZonedDateTime.of(2025, 5, 10, 12, 0, 0, 0, ZoneId.systemDefault())
        remoteItems = listOf(
            Item(3, createdAt = lastYear.plusYears(1).plusHours(1).toInstant()),
            Item(2, createdAt = lastYear.plusYears(1).toInstant()),
            Item(1, createdAt = lastYear.toInstant())
        )
        val shownItems = present(
            socketManager.getFlow(
                separators = { pagingData -> pagingData.insertDateSeparators { it.createdAt } },
                createdAt = { it.createdAt }
            )
        )

        val (thirdItem, secondItem, firstItem) = remoteItems.map { DataType.Data(it, it.createdAt, id = "${it.id}") }
        assertEquals(
            listOf(
                thirdItem,
                secondItem,
                DataType.DateSeparator(secondItem.createdAt, id = "date-2"),
                firstItem,
                DataType.DateSeparator(firstItem.createdAt, id = "date-1")
            ),
            shownItems()
        )
    }

    @Test
    fun `every element has its own id that an update does not change`() = runTest {
        val socketManager = createSocketManager()
        val time = ZonedDateTime.of(2026, 5, 10, 12, 0, 0, 0, ZoneId.systemDefault())
        remoteItems = List(4) { Item(4L - it, createdAt = time.minusDays(it / 2L).toInstant()) }
        val shownItems = present(
            socketManager.getFlow(
                separators = { pagingData ->
                    pagingData.insertDateSeparators { it.createdAt }
                        .insertTimeSeparators<Item>(isAuthor = { it.data.id % 2 == 0L })
                },
                createdAt = { it.createdAt }
            )
        )

        val ids = shownItems().map { it.id }
        assertEquals(10, ids.distinct().size)
        assertEquals(10, ids.size)

        socketManager.update(id = 3, data = remoteItems[1].copy(text = "updated"))
        assertEquals(ids, shownItems().map { it.id })
    }

    private fun TestScope.createSocketManager(loadTime: Long = 0, scope: CoroutineScope = backgroundScope) =
        SocketManager(
            pagingDataFlow = Pager(PagingConfig(pageSize = 10)) { RemoteItems(loadTime) }.flow,
            mapper = { it },
            itemId = { it.id },
            itemCreatedAt = { it.createdAt },
            scope = scope,
            coroutineDispatcher = StandardTestDispatcher(testScheduler)
        )

    private fun <T : Any> TestScope.present(pagingDataFlow: Flow<PagingData<T>>): () -> List<T> {
        val presenter = TestPresenter<T>(StandardTestDispatcher(testScheduler))
        backgroundScope.launch { pagingDataFlow.collectLatest(presenter::collectFrom) }

        return {
            runCurrent()
            presenter.snapshot().items
        }
    }

    private inner class RemoteItems(private val loadTime: Long) : PagingSource<Int, Item>() {
        override fun getRefreshKey(state: PagingState<Int, Item>): Int? = null

        override suspend fun load(params: LoadParams<Int>): LoadResult<Int, Item> {
            delay(loadTime)
            return LoadResult.Page(data = remoteItems, prevKey = null, nextKey = null)
        }
    }

    private class TestPresenter<T : Any>(mainContext: CoroutineContext) : PagingDataPresenter<T>(mainContext) {
        val shownLists = mutableListOf<List<T>>()

        init {
            addOnPagesUpdatedListener { shownLists += snapshot().items }
        }

        override suspend fun presentPagingDataEvent(event: PagingDataEvent<T>) = Unit
    }

    private data class Item(
        val id: Long,
        val text: String = "",
        val createdAt: Instant = Instant.ofEpochSecond(id)
    )

    private class New(override val data: Item) : SocketEvent.New<Item>
    private class Updated(override val data: Item) : SocketEvent.Updated<Item>
    private class Delete(override val data: Item) : SocketEvent.Delete<Item>

    private companion object {
        const val LOAD_TIME = 1_000L
    }
}