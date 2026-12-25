package com.urlaunched.synchronizer.core

import com.urlaunched.android.synchronizer.model.Synchronizable
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ModelSynchronizerListTest {
    @Volatile
    private var list = listOf(Model(1), Model(2), Model(3))

    @Test
    fun `item is updated, deleted and put back to its place`() = runTest {
        synchronizeList()

        ModelSynchronizer.emitUpdate(Model(2, "updated"))
        runCurrent()
        assertEquals(listOf(Model(1), Model(2, "updated"), Model(3)), list)

        ModelSynchronizer.emitDelete(Model(2, "updated"))
        runCurrent()
        assertEquals(listOf(Model(1), Model(3)), list)

        ModelSynchronizer.emitCancelDelete(Model(2, "updated"))
        runCurrent()
        assertEquals(listOf(Model(1), Model(2, "updated"), Model(3)), list)
    }

    @Test
    fun `events are published only by the functions`() {
        assertFalse(ModelSynchronizer.updateModel is MutableSharedFlow<*>)
        assertFalse(ModelSynchronizer.deletedModel is MutableSharedFlow<*>)
        assertFalse(ModelSynchronizer.cancelDeleteModel is MutableSharedFlow<*>)
    }

    @Test
    fun `events of other items change nothing`() = runTest {
        val initialList = list
        synchronizeList()

        ModelSynchronizer.emitUpdate(Model(4))
        ModelSynchronizer.emitDelete(Model(4))
        ModelSynchronizer.emitCancelDelete(Model(2))
        runCurrent()

        assertEquals(initialList, list)
    }

    @Test
    fun `cancelled delete works after the list became shorter`() = runTest {
        synchronizeList()
        ModelSynchronizer.emitDelete(Model(3))
        runCurrent()

        list = listOf(Model(1))
        ModelSynchronizer.emitCancelDelete(Model(3))
        runCurrent()

        assertEquals(listOf(Model(1), Model(3)), list)
    }

    @Test
    fun `cancelled delete does not add an item that is already back`() = runTest {
        synchronizeList()
        ModelSynchronizer.emitDelete(Model(3))
        runCurrent()

        list = listOf(Model(3, "loaded again"), Model(1))
        ModelSynchronizer.emitCancelDelete(Model(3))
        runCurrent()

        assertEquals(listOf(Model(3, "loaded again"), Model(1)), list)
    }

    @Test
    fun `item is deleted by its id`() = runTest {
        synchronizeList()

        ModelSynchronizer.emitDelete(Model(2, "changed on another screen"))
        runCurrent()

        assertEquals(listOf(Model(1), Model(3)), list)
    }

    @Test
    fun `no event of a burst is lost`() = runTest {
        list = List(100) { Model(it) }
        synchronizeList()

        repeat(100) { ModelSynchronizer.emitUpdate(Model(it, "updated")) }
        runCurrent()

        assertEquals(List(100) { Model(it, "updated") }, list)
    }

    @Test
    fun `parallel events do not overwrite each other`() = runBlocking {
        repeat(20) {
            list = List(400) { Model(it) }
            val scope = CoroutineScope(Dispatchers.Default)
            scope.launch { ModelSynchronizer.synchronize<Model, Int>(getList = { list }, onUpdate = { list = it }) }
            ModelSynchronizer.updates.subscriptionCount.first { it == 1 }
            ModelSynchronizer.deletions.subscriptionCount.first { it == 1 }

            joinAll(
                scope.launch { for (id in 0 until 400 step 2) ModelSynchronizer.emitUpdate(Model(id, "updated")) },
                scope.launch { for (id in 1 until 400 step 2) ModelSynchronizer.emitDelete(Model(id)) }
            )
            val expectedList = List(200) { Model(it * 2, "updated") }
            withTimeoutOrNull(2_000) { while (list != expectedList) delay(5) }

            assertEquals(expectedList, list)
            scope.cancel()
            ModelSynchronizer.updates.subscriptionCount.first { it == 0 }
            ModelSynchronizer.deletions.subscriptionCount.first { it == 0 }
        }
    }

    @Test
    fun `one item is followed by its id`() = runTest {
        val updates = mutableListOf<Model>()
        backgroundScope.launch { ModelSynchronizer.synchronize<Model, Int>(id = 2, onUpdate = updates::add) }
        runCurrent()

        ModelSynchronizer.emitUpdate(Model(1, "other"))
        ModelSynchronizer.emitUpdate(Model(2, "updated"))
        runCurrent()

        assertEquals(listOf(Model(2, "updated")), updates)
    }

    @Test
    fun `related model changes the item with the same id`() = runTest {
        backgroundScope.launch {
            ModelSynchronizer.synchronizeRelated<Model, Related, Int>(
                getList = { list },
                map = { model, related -> model.copy(text = related.text) },
                onUpdate = { list = it }
            )
        }
        runCurrent()

        ModelSynchronizer.emitUpdate(Related(2, "related"))
        runCurrent()

        assertEquals(listOf(Model(1), Model(2, "related"), Model(3)), list)
    }

    private fun TestScope.synchronizeList() {
        backgroundScope.launch {
            ModelSynchronizer.synchronize<Model, Int>(getList = { list }, onUpdate = { list = it })
        }
        runCurrent()
    }

    private data class Model(override val id: Int, val text: String = "") : Synchronizable<Int>
    private data class Related(override val id: Int, val text: String) : Synchronizable<Int>
}