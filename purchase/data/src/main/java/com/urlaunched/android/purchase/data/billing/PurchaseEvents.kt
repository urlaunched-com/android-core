package com.urlaunched.android.purchase.data.billing

import com.urlaunched.android.common.response.ErrorData
import com.urlaunched.android.common.response.Response
import com.urlaunched.android.purchase.models.domain.PurchaseDomainModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.isActive

/**
 * Delivers paid purchases and errors to the collectors of [events]. The rules are described in
 * `PurchaseRepository.purchaseCompleted`.
 *
 * Each collector has its own queue. A purchase stays in it until the block of the collector has finished, that is how
 * a purchase is not lost when the collector goes away.
 */
internal class PurchaseEvents(private val onFirstDelivery: (PurchaseDomainModel) -> Unit) {
    private val lock = Any()
    private val collectors = mutableListOf<Collector>()
    private val waitingPurchases = mutableListOf<Event>()
    private val announcedPurchases = linkedMapOf<String, PurchaseDomainModel>()
    private val deliveredTokens = mutableSetOf<String>()

    /** All purchases that were announced since the process started, the last one at the end. */
    val announced: List<PurchaseDomainModel> get() = synchronized(lock) { announcedPurchases.values.toList() }

    val events: Flow<Response<PurchaseDomainModel>> = flow {
        val collector = Collector()
        synchronized(lock) {
            collectors += collector
            collector.queue += waitingPurchases
            waitingPurchases.clear()
        }

        try {
            while (true) {
                val event = synchronized(lock) { collector.queue.firstOrNull() }
                if (event == null) {
                    collector.newEvent.receive()
                } else {
                    try {
                        emit(event.response)
                    } catch (exception: CancellationException) {
                        if (exception.isStopOfOperator()) markDelivered(collector, event)
                        throw exception
                    }
                    markDelivered(collector, event)
                }
            }
        } finally {
            leave(collector)
        }
    }

    /** Does nothing when the purchase was announced before. */
    fun announce(purchase: PurchaseDomainModel) {
        synchronized(lock) {
            if (announcedPurchases.putIfAbsent(purchase.purchaseToken, purchase) == null) {
                enqueue(Event(Response.Success(purchase), purchase))
            }
        }
        wakeCollectors()
    }

    fun announce(error: ErrorData) {
        synchronized(lock) { enqueue(Event(Response.Error(error), purchase = null)) }
        wakeCollectors()
    }

    fun isDelivered(purchaseToken: String): Boolean = synchronized(lock) { purchaseToken in deliveredTokens }

    private fun enqueue(event: Event) {
        collectors.forEach { it.queue += event }
        if (collectors.isEmpty() && event.purchase != null) {
            waitingPurchases += event
        }
    }

    /**
     * Outside of the lock: a collector on the main dispatcher can run its block in here and leave, start another
     * collection or wait for another thread.
     */
    private fun wakeCollectors() {
        synchronized(lock) { collectors.toList() }.forEach { it.newEvent.trySend(Unit) }
    }

    private fun markDelivered(collector: Collector, event: Event) {
        val isFirstDelivery = synchronized(lock) {
            collector.queue.removeAt(0)
            event.purchase != null && deliveredTokens.add(event.purchase.purchaseToken)
        }
        if (isFirstDelivery && event.purchase != null) {
            onFirstDelivery(event.purchase)
        }
    }

    private fun leave(collector: Collector) {
        synchronized(lock) {
            collectors -= collector
            collector.queue
                .filter { event ->
                    event.purchase != null &&
                        event.purchase.purchaseToken !in deliveredTokens &&
                        collectors.none { event in it.queue }
                }
                .forEach(::enqueue)
        }
        wakeCollectors()
    }

    /**
     * Operators like first() stop the flow with an exception after they have taken the event. Every other cancellation
     * comes from the block of the collector, for example its time limit, and the block has not finished. The class of the
     * exception is internal in coroutines. If its text ever changes, a purchase comes twice and is not lost.
     */
    private suspend fun CancellationException.isStopOfOperator(): Boolean =
        currentCoroutineContext().isActive && message == "Flow was aborted, no more elements needed"

    private class Event(val response: Response<PurchaseDomainModel>, val purchase: PurchaseDomainModel?)

    private class Collector {
        val queue = mutableListOf<Event>()
        val newEvent = Channel<Unit>(Channel.CONFLATED)
    }
}