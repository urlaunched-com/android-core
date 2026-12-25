package com.urlaunched.android.common.socket.socketmanager

import androidx.paging.PagingData
import androidx.paging.cachedIn
import androidx.paging.filter
import androidx.paging.insertHeaderItem
import androidx.paging.insertSeparators
import androidx.paging.map
import com.urlaunched.android.common.socket.ActionCableSocketEventMessage
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.transformWhile
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.util.concurrent.atomic.AtomicReference

class SocketManager<I : Any, T : Any>(
    private val pagingDataFlow: Flow<PagingData<I>>,
    private val mapper: (I) -> T,
    private val itemId: (T) -> Long,
    private val itemCreatedAt: (T) -> Instant?,
    private val scope: CoroutineScope,
    private val coroutineDispatcher: CoroutineDispatcher
) {
    // Channel for ability to refresh by lifecycle action
    private val refreshChannel = Channel<Unit>()
    private val updatesSocketJob = AtomicReference<Job?>()
    private val state = MutableStateFlow(State<I, T>())

    fun getFlow(): Flow<PagingData<T>> = refreshChannel
        .receiveAsFlow()
        .onStart { emit(Unit) }
        .flatMapLatest { pagingDataFlow }
        .cachedIn(scope)
        .flatMapLatest { pagingData ->
            // Reset local state on list reload, but not when the screen starts to collect the same data again
            state.update { if (it.pagingData === pagingData) it else State(pagingData) }
            state
        }
        .map { (pagingData, chatsUpdates, chatInserts, chatDeletes) ->
            if (chatsUpdates.isEmpty() && chatInserts.isEmpty()) {
                pagingData.map { mapper(it) }
            } else {
                val flow = pagingData
                    .map { data -> mapper(data) }
                    // An inserted item may also come with a page, it is shown once
                    .filter { chatInserts.contains(itemId(it)).not() }

                chatInserts.values
                    .sortedBy { chat -> itemCreatedAt(chat) }
                    .fold(flow) { acc, data ->
                        acc.insertHeaderItem(item = data)
                    }
            }
                .filter { chatDeletes.contains(itemId(it)).not() }
                .let { data ->
                    if (chatsUpdates.isNotEmpty()) {
                        data.map {
                            chatsUpdates[itemId(it)] ?: it
                        }
                    } else {
                        data
                    }
                }
        }

    fun getFlow(
        separators: SocketManager<I, T>.(PagingData<DataType.Data<T>>) -> PagingData<DataType>,
        createdAt: (T) -> Instant
    ): Flow<PagingData<DataType>> = getFlow().map {
        it.map { data ->
            DataType.Data(data = data, createdAt = createdAt(data), id = itemId(data).toString())
        }.run {
            with(this@SocketManager) {
                separators(this@run)
            }
        }
    }

    fun <T> PagingData<DataType.Data<T>>.insertDateSeparators(createdAt: (DataType.Data<T>) -> Instant) =
        insertSeparators { before: DataType.Data<T>?, after: DataType.Data<T>? ->
            val dateBefore = before?.let(createdAt)
            val dateAfter = after?.let(createdAt)
            val localDateBefore = dateBefore?.atZone(ZoneId.systemDefault())?.toLocalDate()
            val localDateAfter = dateAfter?.atZone(ZoneId.systemDefault())?.toLocalDate()

            when {
                dateAfter == null && dateBefore != null -> {
                    DataType.DateSeparator(time = dateBefore, id = "date-${before.id}")
                }

                dateBefore != null && localDateBefore != localDateAfter -> {
                    DataType.DateSeparator(time = dateBefore, id = "date-${before.id}")
                }

                else -> null
            }
        }

    fun <T> PagingData<DataType>.insertTimeSeparators(
        isAuthor: (DataType.Data<T>) -> Boolean,
        maxDurationBetweenData: Duration? = null
    ) = insertSeparators { before: DataType?, after: DataType? ->
        val beforeData = (before as? DataType.Data<T>)
        val afterData = (after as? DataType.Data<T>)

        when {
            before == null && after is DataType.Data<*> -> {
                DataType.TimeSeparator(data = after.data, id = "time-${after.id}")
            }

            before is DataType.DateSeparator && (after as? DataType.Data<*>) != null -> {
                DataType.TimeSeparator(data = after.data, id = "time-${after.id}")
            }

            beforeData?.let(isAuthor) == false && afterData?.let(isAuthor) == true -> {
                DataType.TimeSeparator(data = after.data, id = "time-${after.id}")
            }

            beforeData?.let(isAuthor) == true && afterData?.let(isAuthor) == false -> {
                DataType.TimeSeparator(data = after.data, id = "time-${after.id}")
            }

            beforeData != null && afterData != null && maxDurationBetweenData != null && Duration.between(
                afterData.createdAt,
                beforeData.createdAt
            ) > maxDurationBetweenData -> {
                DataType.TimeSeparator(data = after.data, id = "time-${after.id}")
            }

            else -> null
        }
    }

    fun handleSocketAction(id: Long, data: SocketEvent<T>) {
        when (data) {
            is SocketEvent.New -> insert(id, data.data)
            is SocketEvent.Updated -> update(id, data.data)
            is SocketEvent.Delete -> delete(id, data.data)
        }
    }

    fun mapHandleSocketAction(id: Long, data: SocketEvent<I>) {
        when (data) {
            is SocketEvent.New -> insert(id, mapper(data.data))
            is SocketEvent.Updated -> update(id, mapper(data.data))
            is SocketEvent.Delete -> delete(id, mapper(data.data))
        }
    }

    private fun insert(id: Long, data: T) {
        state.update { current ->
            // What was known about the item before is out of date
            current.copy(
                updates = current.updates.minus(id),
                inserts = current.inserts.plus(id to data),
                deletes = current.deletes.minus(id)
            )
        }
    }

    fun update(id: Long, data: T) {
        state.update { current ->
            current.copy(updates = current.updates.plus(id to data))
        }
    }

    fun delete(id: Long, data: T) {
        state.update { current ->
            current.copy(deletes = current.deletes.plus(id to data))
        }
    }

    fun cancelDelete(id: Long) {
        state.update { current ->
            current.copy(deletes = current.deletes.minus(id))
        }
    }

    fun mapUpdate(id: Long, data: I) {
        update(id, mapper(data))
    }

    fun <S> subscribeUpdatesFromRemote(
        flow: Flow<ActionCableSocketEventMessage<S>>,
        onEvent: (ActionCableSocketEventMessage<S>) -> Unit
    ) {
        // Starts only when cancel() and the next subscription can already see it
        val job = scope.launch(coroutineDispatcher, start = CoroutineStart.LAZY) {
            var resubscribeDelay = INITIAL_RESUBSCRIBE_DELAY

            do {
                var isFailed = false
                // Runs next to the subscription, so after an error on a long connection there is nothing left to wait for
                var pause = launchDelay(resubscribeDelay)

                flow
                    .transformWhile { socketMessage ->
                        emit(socketMessage)
                        socketMessage !is ActionCableSocketEventMessage.Error
                    }
                    .collect { socketMessage ->
                        when (socketMessage) {
                            is ActionCableSocketEventMessage.Error -> {
                                isFailed = true
                            }

                            is ActionCableSocketEventMessage.Subscribed, is ActionCableSocketEventMessage.Message -> {
                                if (resubscribeDelay != INITIAL_RESUBSCRIBE_DELAY) {
                                    resubscribeDelay = INITIAL_RESUBSCRIBE_DELAY
                                    pause.cancel()
                                    pause = launchDelay(resubscribeDelay)
                                }
                            }

                            else -> {}
                        }

                        onEvent(socketMessage)
                    }

                if (isFailed) {
                    // Quietly resubscribe on network error, but wait longer after every failure in a row
                    pause.join()
                    resubscribeDelay = (resubscribeDelay * 2).coerceAtMost(MAX_RESUBSCRIBE_DELAY)
                } else {
                    pause.cancel()
                }
            } while (isFailed)
        }

        updatesSocketJob.getAndSet(job)?.cancel()
        job.start()
    }

    private fun CoroutineScope.launchDelay(timeMillis: Long) = launch { delay(timeMillis) }

    fun refresh() {
        scope.launch(coroutineDispatcher) {
            refreshChannel.send(Unit)
        }
    }

    fun cancel() {
        updatesSocketJob.get()?.cancel()
    }

    // One value, so that nobody sees the old data without its changes when both are replaced
    private data class State<I : Any, T : Any>(
        val pagingData: PagingData<I> = PagingData.empty(),
        val updates: Map<Long, T> = emptyMap(),
        val inserts: Map<Long, T> = emptyMap(),
        val deletes: Map<Long, T> = emptyMap()
    )
}

private const val INITIAL_RESUBSCRIBE_DELAY = 1_000L
private const val MAX_RESUBSCRIBE_DELAY = 30_000L