package com.urlaunched.synchronizer.core

import androidx.paging.PagingData
import androidx.paging.cachedIn
import androidx.paging.filter
import androidx.paging.map
import com.urlaunched.android.synchronizer.model.Synchronizable
import com.urlaunched.synchronizer.core.ModelSynchronizer.cancelDeleteModel
import com.urlaunched.synchronizer.core.ModelSynchronizer.deletedModel
import com.urlaunched.synchronizer.core.ModelSynchronizer.emitUpdate
import com.urlaunched.synchronizer.core.ModelSynchronizer.updateModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.Collections

object ModelSynchronizer {
    // A loaded page publishes all its items at once, slow collectors must not lose any of them
    private const val EVENTS_BUFFER_CAPACITY = 1_024

    internal val updates = eventsFlow()
    internal val deletions = eventsFlow()
    internal val deletionCancellations = eventsFlow()

    val updateModel: SharedFlow<Synchronizable<*>> = updates.asSharedFlow()
    val deletedModel: SharedFlow<Synchronizable<*>> = deletions.asSharedFlow()
    val cancelDeleteModel: SharedFlow<Synchronizable<*>> = deletionCancellations.asSharedFlow()

    suspend inline fun <reified ACTUAL : Synchronizable<ID>, ID> synchronize(
        crossinline getList: () -> List<ACTUAL>,
        crossinline onUpdate: (updatedList: List<ACTUAL>) -> Unit
    ) {
        // Every kind of event reads the list and writes it back, so only one of them may do it at a time
        val mutex = Mutex()

        coroutineScope {
            launch {
                updateModel
                    .filterIsInstance<ACTUAL>()
                    .collect { updatedData ->
                        mutex.withLock {
                            onUpdate(
                                getList().map { currentItem ->
                                    if (currentItem.id == updatedData.id) {
                                        updatedData
                                    } else {
                                        currentItem
                                    }
                                }
                            )
                        }
                    }
            }

            val deletedItemsPositions = mutableMapOf<ID, Int>()

            launch {
                deletedModel
                    .filterIsInstance<ACTUAL>()
                    .collect { deletedModel ->
                        mutex.withLock {
                            val currentList = getList()
                            val index = currentList.indexOfFirst { item -> item.id == deletedModel.id }

                            if (index != -1) {
                                deletedItemsPositions[deletedModel.id] = index

                                onUpdate(
                                    currentList.filter { item -> item.id != deletedModel.id }
                                )
                            }
                        }
                    }
            }

            launch {
                cancelDeleteModel
                    .filterIsInstance<ACTUAL>()
                    .collect { cancelDeleteModel ->
                        mutex.withLock {
                            val currentList = getList()
                            val index = deletedItemsPositions.remove(cancelDeleteModel.id)

                            // The list may have been loaded again since the item was deleted
                            if (index != null && currentList.none { item -> item.id == cancelDeleteModel.id }) {
                                onUpdate(
                                    currentList.toMutableList().apply {
                                        add(index.coerceAtMost(size), cancelDeleteModel)
                                    }
                                )
                            }
                        }
                    }
            }
        }
    }

    suspend inline fun <reified ACTUAL : Synchronizable<ID>, reified RELATED : Synchronizable<ID>, ID> synchronizeRelated(
        crossinline getList: () -> List<ACTUAL>,
        crossinline map: (ACTUAL, RELATED) -> ACTUAL,
        crossinline onUpdate: (updatedList: List<ACTUAL>) -> Unit
    ) {
        updateModel
            .filterIsInstance<RELATED>()
            .collect { updatedData ->
                val currentList = getList()

                onUpdate(
                    currentList.map { currentItem ->
                        if (currentItem.id == updatedData.id) {
                            map(currentItem, updatedData)
                        } else {
                            currentItem
                        }
                    }
                )
            }
    }

    suspend inline fun <reified ACTUAL : Synchronizable<ID>, ID> synchronize(
        id: ID,
        crossinline onUpdate: (ACTUAL) -> Unit
    ) {
        updateModel
            .filterIsInstance<ACTUAL>()
            .filter { it.id == id }
            .collect { updatedItem ->
                onUpdate(updatedItem)
            }
    }

    inline fun <reified ACTUAL : Synchronizable<*>> getUpdatesFlow(): Flow<ACTUAL> =
        updateModel.filterIsInstance<ACTUAL>()

    suspend fun emitUpdate(value: Synchronizable<*>) {
        updates.emit(value)
    }

    suspend fun emitDelete(value: Synchronizable<*>) {
        deletions.emit(value)
    }

    suspend fun emitCancelDelete(value: Synchronizable<*>) {
        deletionCancellations.emit(value)
    }

    private fun eventsFlow() = MutableSharedFlow<Synchronizable<*>>(
        extraBufferCapacity = EVENTS_BUFFER_CAPACITY,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
}

/**
 * Applies the updates of the related models to the loaded items and publishes the related model of every loaded item.
 * An item is published again only when its related model differs from the one published before.
 *
 * The updates are listened to from the first collection until [coroutineScope] is cancelled, also while nobody collects
 * the result. When this is called again and again, for example in `flatMapLatest`, every call needs its own scope.
 *
 * @param cacheResult false when the result is changed further and then cached by the caller.
 */
inline fun <reified ACTUAL : Synchronizable<ID>, reified RELATED : Synchronizable<ID>, ID> Flow<PagingData<ACTUAL>>.synchronizeRelated(
    coroutineScope: CoroutineScope,
    crossinline mapRelatedToActual: (ACTUAL, RELATED) -> ACTUAL,
    crossinline mapActualToRelated: (ACTUAL) -> RELATED,
    coroutineDispatcher: CoroutineDispatcher = Dispatchers.IO,
    cacheResult: Boolean = true
): Flow<PagingData<ACTUAL>> {
    val accumulatedUpdates = MutableStateFlow<Map<ID, RELATED>>(mapOf())
    val publishedItems = Collections.synchronizedMap(mutableMapOf<ID, RELATED>())

    val pagingDataFlow = channelFlow {
        launch(coroutineDispatcher, start = CoroutineStart.UNDISPATCHED) {
            updateModel
                .filterIsInstance<RELATED>()
                .collect { modelUpdate ->
                    accumulatedUpdates.update { currentData ->
                        currentData + Pair(modelUpdate.id, modelUpdate)
                    }
                }
        }

        this@synchronizeRelated.collect { pagingData ->
            send(
                pagingData.map { item ->
                    val related = mapActualToRelated(item)
                    // The same items also come again without a reload, that must not undo the updates received since
                    if (publishedItems.put(related.id, related) != related) {
                        // An old update must not cover the loaded item until its own event has come back
                        accumulatedUpdates.update { currentData -> currentData + Pair(related.id, related) }
                        emitUpdate(related)
                    }

                    item
                }
            )
        }
    }

    val result = combine(
        pagingDataFlow.cachedIn(coroutineScope),
        accumulatedUpdates
    ) { pagingData, _ ->
        pagingData.map { item ->
            // A page is mapped when it has loaded, by then the updates may be newer than the ones of this emission
            accumulatedUpdates.value[item.id]?.let { mapRelatedToActual(item, it) } ?: item
        }
    }

    return if (cacheResult) result.cachedIn(coroutineScope) else result
}

/**
 * Applies the updates and deletions of the models to the loaded items and publishes every loaded item as an update.
 * An item is published again only when it differs from the one published before. When the source itself changes an
 * item, it counts as newer than the updates received before, so change the items after this function, not before it.
 * The models need `equals`, as data classes have, otherwise every item that comes again undoes its updates.
 *
 * The events are listened to from the first collection until [coroutineScope] is cancelled, also while nobody collects
 * the result. When this is called again and again, for example in `flatMapLatest`, every call needs its own scope.
 *
 * @param cacheResult false when the result is changed further and then cached by the caller.
 */
inline fun <reified MODEL : Synchronizable<ID>, ID> Flow<PagingData<MODEL>>.synchronize(
    coroutineScope: CoroutineScope,
    coroutineDispatcher: CoroutineDispatcher = Dispatchers.IO,
    cacheResult: Boolean = true
): Flow<PagingData<MODEL>> {
    val accumulatedUpdates = MutableStateFlow<Map<ID, MODEL>>(mapOf())
    val publishedItems = Collections.synchronizedMap(mutableMapOf<ID, MODEL>())
    val accumulatedDeletions = MutableStateFlow<Map<ID, MODEL>>(mapOf())

    val pagingDataFlow = channelFlow {
        launch(coroutineDispatcher, start = CoroutineStart.UNDISPATCHED) {
            updateModel
                .filterIsInstance<MODEL>()
                .collect { modelUpdate ->
                    accumulatedUpdates.update { currentData ->
                        currentData + Pair(modelUpdate.id, modelUpdate)
                    }
                }
        }

        launch(coroutineDispatcher, start = CoroutineStart.UNDISPATCHED) {
            deletedModel
                .filterIsInstance<MODEL>()
                .collect { modelDeletion ->
                    accumulatedDeletions.update { currentData ->
                        currentData + Pair(modelDeletion.id, modelDeletion)
                    }
                }
        }

        launch(coroutineDispatcher, start = CoroutineStart.UNDISPATCHED) {
            cancelDeleteModel
                .filterIsInstance<MODEL>()
                .collect { modelDeletionCancellation ->
                    accumulatedDeletions.update { currentData ->
                        currentData - modelDeletionCancellation.id
                    }
                }
        }

        this@synchronize.collect { pagingData ->
            send(
                pagingData.map { item ->
                    // The same items also come again without a reload, that must not undo the updates received since
                    if (publishedItems.put(item.id, item) != item) {
                        // An old update must not cover the loaded item until its own event has come back
                        accumulatedUpdates.update { currentData -> currentData + Pair(item.id, item) }
                        emitUpdate(item)
                    }

                    item
                }
            )
        }
    }

    val result = combine(
        pagingDataFlow.cachedIn(coroutineScope),
        accumulatedUpdates,
        accumulatedDeletions
    ) { pagingData, _, deletedData ->
        pagingData
            .filter { item ->
                !deletedData.contains(item.id)
            }
            .map { item ->
                // A page is mapped when it has loaded, by then the updates may be newer than the ones of this emission
                accumulatedUpdates.value[item.id] ?: item
            }
    }

    return if (cacheResult) result.cachedIn(coroutineScope) else result
}