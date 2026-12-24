package com.urlaunched.synchronizer.core

import android.util.Log
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.PagingDataEvent
import androidx.paging.PagingDataPresenter
import androidx.paging.PagingSource
import androidx.paging.PagingState
import androidx.paging.cachedIn
import androidx.paging.map
import com.urlaunched.android.synchonizer.model.Synchronizable
import io.mockk.every
import io.mockk.mockkStatic
import io.mockk.unmockkAll
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.plus
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ModelSynchronizerPagingTest {
    private val remoteItems = MutableStateFlow(listOf(Model(1), Model(2), Model(3)))
    private val pagingDataFlow = remoteItems.flatMapLatest { items ->
        Pager(PagingConfig(pageSize = PAGE_SIZE, initialLoadSize = PAGE_SIZE, prefetchDistance = 1)) {
            RemoteItems(items)
        }.flow
    }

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
    fun `item is updated, deleted and put back`() = runTest {
        val screen = Screen(this, synchronizedFlow())
        assertEquals(remoteItems.value, screen.items())

        ModelSynchronizer.emitUpdate(Model(2, "updated"))
        ModelSynchronizer.emitDelete(Model(1))
        assertEquals(listOf(Model(2, "updated"), Model(3)), screen.items())

        ModelSynchronizer.emitCancelDelete(Model(1))
        assertEquals(listOf(Model(1), Model(2, "updated"), Model(3)), screen.items())
    }

    @Test
    fun `changes made while the list is not on the screen are not lost`() = runTest {
        val pagingDataFlow = synchronizedFlow()
        val screen = Screen(this, pagingDataFlow)
        screen.items()
        screen.close()

        ModelSynchronizer.emitUpdate(Model(2, "updated"))
        ModelSynchronizer.emitDelete(Model(1))
        runCurrent()

        assertEquals(listOf(Model(2, "updated"), Model(3)), Screen(this, pagingDataFlow).items())
    }

    @Test
    fun `reloaded items replace the old updates`() = runTest {
        val screen = Screen(this, synchronizedFlow())
        screen.items()
        repeat(3) { ModelSynchronizer.emitUpdate(Model(it + 1, "old update")) }
        val updatedItems = screen.items()
        assertEquals(List(3) { Model(it + 1, "old update") }, updatedItems)
        screen.shownLists.clear()

        remoteItems.value = List(4) { Model(it + 1, "reloaded") }

        assertEquals(remoteItems.value, screen.items())
        assertEquals(emptyList<List<Model>>(), screen.shownLists - setOf(updatedItems, remoteItems.value))
    }

    @Test
    fun `every loaded item is published once for the other screens`() = runTest {
        val publishedItems = mutableListOf<Model>()
        backgroundScope.launch { ModelSynchronizer.getUpdatesFlow<Model>().collect(publishedItems::add) }
        val pagingDataFlow = synchronizedFlow()
        remoteItems.value += Model(1)

        Screen(this, pagingDataFlow).items()
        Screen(this, pagingDataFlow).items()

        assertEquals(remoteItems.value.dropLast(1), publishedItems)
    }

    @Test
    fun `flow that nobody has collected does not listen to events`() = runTest {
        synchronizedFlow()
        relatedFlow()
        runCurrent()

        assertEquals(listOf(0, 0, 0), subscriptionCounts())
    }

    @Test
    fun `flow does not listen to events after its scope is cancelled`() = runTest {
        val scope = backgroundScope + Job(backgroundScope.coroutineContext.job)
        Screen(this, synchronizedFlow(scope)).items()
        Screen(this, relatedFlow(scope)).items()
        assertEquals(listOf(2, 1, 1), subscriptionCounts())

        scope.cancel()
        runCurrent()

        assertEquals(listOf(0, 0, 0), subscriptionCounts())
    }

    @Test
    fun `related model changes the item with the same id`() = runTest {
        val screen = Screen(this, relatedFlow())
        assertEquals(remoteItems.value, screen.items())

        ModelSynchronizer.emitUpdate(Related(2, "related"))

        assertEquals(listOf(Model(1), Model(2, shelf = "related"), Model(3)), screen.items())
    }

    @Test
    fun `related update stays when another item changes`() = runTest {
        val screen = Screen(this, chainedFlow())
        screen.items()
        ModelSynchronizer.emitUpdate(Related(1, "favorite"))
        assertEquals(listOf(Model(1, shelf = "favorite"), Model(2), Model(3)), screen.items())

        ModelSynchronizer.emitUpdate(Model(2, "updated"))

        assertEquals(listOf(Model(1, shelf = "favorite"), Model(2, "updated"), Model(3)), screen.items())
    }

    @Test
    fun `updates stay when the next page is loaded`() = runTest {
        remoteItems.value = List(2 * PAGE_SIZE) { Model(it) }
        val screen = Screen(this, chainedFlow())
        assertEquals(remoteItems.value.take(PAGE_SIZE), screen.items())
        ModelSynchronizer.emitUpdate(Related(1, "favorite"))
        ModelSynchronizer.emitUpdate(Model(2, "updated"))
        screen.items()

        screen.scrollToEnd()

        val expectedItems = listOf(Model(0), Model(1, shelf = "favorite"), Model(2, "updated"))
        assertEquals(expectedItems + remoteItems.value.drop(3), screen.items())
    }

    @Test
    fun `update stays when the source emits the same items again`() = runTest {
        val favorites = MutableStateFlow(emptySet<Int>())
        val pagingDataFlow = pagingDataFlow
            .cachedIn(backgroundScope)
            .combine(favorites) { pagingData, ids ->
                pagingData.map { if (it.id in ids) it.copy(shelf = "favorite") else it.copy() }
            }
            .synchronize(backgroundScope, StandardTestDispatcher(testScheduler))
        val screen = Screen(this, pagingDataFlow)
        screen.items()
        ModelSynchronizer.emitUpdate(Model(1, "updated"))
        assertEquals(listOf(Model(1, "updated"), Model(2), Model(3)), screen.items())

        favorites.value = setOf(2)

        assertEquals(listOf(Model(1, "updated"), Model(2, shelf = "favorite"), Model(3)), screen.items())
    }

    @Test
    fun `reload with new data of the server replaces the updates in a chain`() = runTest {
        val screen = Screen(this, chainedFlow())
        screen.items()
        ModelSynchronizer.emitUpdate(Related(1, "favorite"))
        ModelSynchronizer.emitUpdate(Model(2, "updated"))
        screen.items()

        remoteItems.value = listOf(Model(1, shelf = "read"), Model(2, "from server"), Model(3))

        assertEquals(remoteItems.value, screen.items())
    }

    @Test
    fun `update stays when a reload brings the item as it was before`() = runTest {
        val screen = Screen(this, synchronizedFlow())
        screen.items()
        ModelSynchronizer.emitUpdate(Model(1, "updated"))
        screen.items()

        remoteItems.value = remoteItems.value.take(2)

        assertEquals(listOf(Model(1, "updated"), Model(2)), screen.items())
    }

    @Test
    fun `chain publishes every item once`() = runTest {
        remoteItems.value = List(30 * PAGE_SIZE) { Model(it) }
        val publishedModels = mutableListOf<Synchronizable<*>>()
        backgroundScope.launch { ModelSynchronizer.updateModel.collect(publishedModels::add) }
        val screen = Screen(this, chainedFlow())

        while (screen.items().size < remoteItems.value.size) screen.scrollToEnd()

        assertEquals(remoteItems.value, publishedModels.filterIsInstance<Model>())
        assertEquals(remoteItems.value.map { Related(it.id, it.shelf) }, publishedModels.filterIsInstance<Related>())
    }

    @Test
    fun `result without a cache can be changed and cached by the caller`() = runTest {
        val pagingDataFlow = pagingDataFlow
            .synchronize(backgroundScope, StandardTestDispatcher(testScheduler), cacheResult = false)
            .map { pagingData -> pagingData.map { it.copy(text = it.text + "!") } }
            .cachedIn(backgroundScope)
        val screen = Screen(this, pagingDataFlow)
        screen.items()

        ModelSynchronizer.emitUpdate(Model(2, "updated"))

        assertEquals(listOf(Model(1, "!"), Model(2, "updated!"), Model(3, "!")), screen.items())
    }

    private fun TestScope.synchronizedFlow(coroutineScope: CoroutineScope = backgroundScope) =
        pagingDataFlow.synchronize(coroutineScope, StandardTestDispatcher(testScheduler))

    private fun TestScope.chainedFlow() = relatedFlow(pagingDataFlow = synchronizedFlow())

    private fun TestScope.relatedFlow(
        coroutineScope: CoroutineScope = backgroundScope,
        pagingDataFlow: Flow<PagingData<Model>> = this@ModelSynchronizerPagingTest.pagingDataFlow
    ) = pagingDataFlow.synchronizeRelated<Model, Related, Int>(
        coroutineScope = coroutineScope,
        mapRelatedToActual = { model, related -> model.copy(shelf = related.shelf) },
        mapActualToRelated = { model -> Related(model.id, model.shelf) },
        coroutineDispatcher = StandardTestDispatcher(testScheduler)
    )

    private fun subscriptionCounts() = with(ModelSynchronizer) {
        listOf(updateModel, deletedModel, cancelDeleteModel).map { it.subscriptionCount.value }
    }

    private class Screen(private val testScope: TestScope, pagingDataFlow: Flow<PagingData<Model>>) {
        private val presenter = object : PagingDataPresenter<Model>(StandardTestDispatcher(testScope.testScheduler)) {
            override suspend fun presentPagingDataEvent(event: PagingDataEvent<Model>) = Unit
        }
        val shownLists = mutableListOf<List<Model>>()
        private val job = testScope.backgroundScope.launch { pagingDataFlow.collectLatest(presenter::collectFrom) }

        init {
            presenter.addOnPagesUpdatedListener { shownLists += presenter.snapshot().items }
        }

        fun items(): List<Model> {
            testScope.runCurrent()
            return presenter.snapshot().items
        }

        fun scrollToEnd() {
            presenter[presenter.size - 1]
        }

        fun close() = job.cancel()
    }

    private class RemoteItems(private val items: List<Model>) : PagingSource<Int, Model>() {
        override fun getRefreshKey(state: PagingState<Int, Model>): Int? = null

        override suspend fun load(params: LoadParams<Int>): LoadResult<Int, Model> {
            val pages = items.chunked(PAGE_SIZE)
            val page = params.key ?: 0
            val nextPage = (page + 1).takeIf { it in pages.indices }
            return LoadResult.Page(data = pages[page], prevKey = null, nextKey = nextPage)
        }
    }

    private data class Model(override val id: Int, val text: String = "", val shelf: String = "") : Synchronizable<Int>
    private data class Related(override val id: Int, val shelf: String) : Synchronizable<Int>

    private companion object {
        const val PAGE_SIZE = 20
    }
}