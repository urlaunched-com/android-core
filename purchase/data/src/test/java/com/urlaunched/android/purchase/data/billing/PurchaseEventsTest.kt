package com.urlaunched.android.purchase.data.billing

import com.urlaunched.android.common.response.getOrNull
import com.urlaunched.android.purchase.models.domain.PurchaseDomainModel
import com.urlaunched.android.purchase.models.domain.PurchaseStateDomainModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.concurrent.ConcurrentLinkedQueue

class PurchaseEventsTest {
    // A lost purchase ends in the time limit
    @Test(timeout = 60_000)
    fun `purchases of several threads arrive once each while collectors come and go`() = runBlocking {
        val expected = List(THREADS * PURCHASES) { "$it" }
        val received = ConcurrentLinkedQueue<String>()
        val events = PurchaseEvents(onFirstDelivery = {})

        expected.chunked(PURCHASES).forEach { tokens ->
            launch(Dispatchers.Default) { tokens.forEach { events.announce(purchase(it)) } }
        }
        while (received.size < expected.size) {
            withTimeoutOrNull(1) {
                events.events.collect { event -> received += event.getOrNull()?.purchaseToken.orEmpty() }
            }
        }

        assertEquals(expected.toSet(), received.toSet())
        assertEquals(expected.size, received.size)
    }

    private fun purchase(token: String) = PurchaseDomainModel(
        productIds = listOf("product"),
        purchaseToken = token,
        orderId = null,
        state = PurchaseStateDomainModel.PURCHASED,
        isAcknowledged = false
    )

    private companion object {
        const val THREADS = 8
        const val PURCHASES = 2_000
    }
}