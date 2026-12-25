package com.urlaunched.android.purchase.data.repository

import com.android.billingclient.api.BillingClient.BillingResponseCode
import com.android.billingclient.api.BillingClient.OnPurchasesUpdatedSubResponseCode
import com.android.billingclient.api.Purchase.PurchaseState
import com.android.billingclient.api.QueryPurchasesParams
import com.urlaunched.android.common.response.Response
import com.urlaunched.android.purchase.data.FakeGooglePlay
import com.urlaunched.android.purchase.data.OLD_PRODUCT_ID
import com.urlaunched.android.purchase.data.PRODUCT_ID
import com.urlaunched.android.purchase.data.purchase
import com.urlaunched.android.purchase.data.requireData
import com.urlaunched.android.purchase.data.short
import com.urlaunched.android.purchase.data.subscription
import com.urlaunched.android.purchase.data.typedError
import com.urlaunched.android.purchase.domain.errors.PurchaseError
import com.urlaunched.android.purchase.models.domain.PurchaseStateDomainModel
import com.urlaunched.android.purchase.models.domain.PurchaseTypeDomainModel.SUBSCRIPTION
import com.urlaunched.android.purchase.models.domain.SubscriptionReplacementDomainModel
import com.urlaunched.android.purchase.models.domain.SubscriptionReplacementModeTypeDomainModel
import io.mockk.every
import io.mockk.unmockkAll
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PurchaseCompletedTest {
    private val googlePlay = FakeGooglePlay()

    @After
    fun tearDown() = unmockkAll()

    @Test
    fun `a paid purchase comes as a success`() = runTest {
        val repository = openPaymentSheet()
        val events = collect(repository)

        googlePlay.update(purchase("token"))
        runCurrent()

        assertEquals(listOf("token"), events)
    }

    @Test
    fun `a cancelled payment comes as an error`() = runTest {
        val repository = openPaymentSheet()
        val events = collect(repository)

        googlePlay.updateError(BillingResponseCode.USER_CANCELED)
        runCurrent()

        assertEquals(listOf("USER_CANCELLED"), events)
    }

    @Test
    fun `a declined payment tells the reason`() = runTest {
        val repository = openPaymentSheet()
        val events = collect(repository)

        googlePlay.updateError(
            BillingResponseCode.ERROR,
            OnPurchasesUpdatedSubResponseCode.PAYMENT_DECLINED_DUE_TO_INSUFFICIENT_FUNDS
        )
        runCurrent()

        assertEquals(listOf("PAYMENT_DECLINED"), events)
    }

    @Test
    fun `an old error does not reach a new collector`() = runTest {
        val repository = openPaymentSheet()

        googlePlay.updateError(BillingResponseCode.USER_CANCELED)
        val events = collect(repository)

        assertEquals(emptyList<String>(), events)
    }

    @Test
    fun `an old purchase does not reach a new collector`() = runTest {
        val repository = openPaymentSheet()
        val events = collect(repository)
        googlePlay.update(purchase("token"))
        runCurrent()

        val newEvents = collect(repository)

        assertEquals(listOf("token"), events)
        assertEquals(emptyList<String>(), newEvents)
    }

    @Test
    fun `purchases without a collector wait for the first one only`() = runTest {
        val repository = openPaymentSheet()

        googlePlay.update(purchase("a"), purchase("b"))
        val events = collect(repository)
        val otherEvents = collect(repository)

        assertEquals(listOf("a", "b"), events)
        assertEquals(emptyList<String>(), otherEvents)
    }

    @Test
    fun `all present collectors get a purchase`() = runTest {
        val repository = openPaymentSheet()
        val events = collect(repository)
        val otherEvents = collect(repository)

        googlePlay.update(purchase("token"))
        runCurrent()

        assertEquals(listOf("token"), events)
        assertEquals(listOf("token"), otherEvents)
    }

    @Test
    fun `a collector that stops at once does not take the purchase from the others`() = runTest {
        listOf(1, 2).forEach { othersCount ->
            val repository = openPaymentSheet()
            val events = mutableListOf<String>()
            // On the main dispatcher the listener of Google Play itself runs the collectors, as here
            backgroundScope.launch(Dispatchers.Unconfined) { events += repository.purchaseCompleted.first().short }
            repeat(othersCount) {
                backgroundScope.launch(Dispatchers.Unconfined) {
                    repository.purchaseCompleted.collect { events += it.short }
                }
            }

            googlePlay.update(purchase("token"))

            assertEquals(List(othersCount + 1) { "token" }, events)
        }
    }

    @Test
    fun `purchases that a closed screen did not finish go to the next collector`() = runTest {
        val repository = openPaymentSheet()
        val started = mutableListOf<String>()
        val screen = backgroundScope.launch {
            repository.purchaseCompleted.collect {
                started += it.short
                awaitCancellation()
            }
        }
        runCurrent()
        googlePlay.update(purchase("a"), purchase("b"))
        runCurrent()

        screen.cancel()
        runCurrent()
        val events = collect(repository)

        assertEquals(listOf("a"), started)
        assertEquals(listOf("a", "b"), events)
    }

    @Test
    fun `a purchase that a closed screen did not finish goes to a collector that is there already`() = runTest {
        val repository = openPaymentSheet()
        val screen = backgroundScope.launch { repository.purchaseCompleted.collect { awaitCancellation() } }
        runCurrent()
        googlePlay.update(purchase("token"))
        runCurrent()
        val events = collect(repository)
        assertEquals(emptyList<String>(), events)

        screen.cancel()
        runCurrent()

        assertEquals(listOf("token"), events)
    }

    @Test
    fun `a collector that still works on a purchase does not get it again from a closed screen`() = runTest {
        val repository = openPaymentSheet()
        val events = mutableListOf<String>()
        val screen = backgroundScope.launch { repository.purchaseCompleted.collect { awaitCancellation() } }
        backgroundScope.launch {
            repository.purchaseCompleted.collect {
                events += it.short
                delay(1_000)
            }
        }
        runCurrent()
        googlePlay.update(purchase("token"))
        runCurrent()

        screen.cancel()
        advanceTimeBy(5_000)

        assertEquals(listOf("token"), events)
    }

    @Test
    fun `a purchase that is taken in the moment of a cancellation comes back`() = runTest {
        val repository = openPaymentSheet()
        googlePlay.update(purchase("token"))
        backgroundScope.launch {
            repository.purchaseCompleted.first {
                cancel()
                true
            }
        }
        runCurrent()

        assertEquals(listOf("token"), collect(repository))
    }

    @Test
    fun `a payment sheet ends once`() = runTest {
        val repository = openPaymentSheet()
        val events = collect(repository)

        googlePlay.updateError(BillingResponseCode.USER_CANCELED)
        googlePlay.updateError(BillingResponseCode.ITEM_ALREADY_OWNED)
        repository.makePurchase(googlePlay.activity, SUBSCRIPTION, PRODUCT_ID)
        googlePlay.update(purchase("token"))
        googlePlay.updateError(BillingResponseCode.ITEM_ALREADY_OWNED)
        runCurrent()

        assertEquals(listOf("USER_CANCELLED", "token"), events)
    }

    @Test
    fun `an earlier purchase of the product does not hide a payment sheet without a purchase`() = runTest {
        val repository = openPaymentSheet()
        val events = collect(repository)
        googlePlay.update(purchase("token"))
        repository.makePurchase(googlePlay.activity, SUBSCRIPTION, PRODUCT_ID)

        googlePlay.updateWithoutPurchases()
        runCurrent()

        assertEquals(listOf("token", "UNKNOWN"), events)
    }

    @Test
    fun `a purchase goes to the next collector when the block fails`() = runTest {
        val serverCall = CompletableDeferred<Unit>().apply { cancel() }
        val failures = mapOf<String, suspend () -> Unit>(
            "exception" to { error("server") },
            "time limit" to { withTimeout(5_000) { awaitCancellation() } },
            "cancelled server call" to { serverCall.await() }
        )

        failures.forEach { (name, serverRequest) ->
            val repository = googlePlay.repository(this)
            googlePlay.oneTimePurchases = listOf(purchase("token"))
            repository.refreshPurchases()
            backgroundScope.launch { runCatching { repository.purchaseCompleted.collect { serverRequest() } } }
            advanceTimeBy(6_000)

            assertEquals(name, listOf("token"), collect(repository))
        }
    }

    @Test
    fun `a purchase that another collector finished does not come back`() = runTest {
        val repository = openPaymentSheet()
        val screen = backgroundScope.launch { repository.purchaseCompleted.collect { awaitCancellation() } }
        val events = collect(repository)
        googlePlay.update(purchase("token"))
        runCurrent()

        screen.cancel()
        runCurrent()

        assertEquals(listOf("token"), events)
        assertEquals(emptyList<String>(), collect(repository))
    }

    @Test
    fun `an error that a closed screen did not finish does not come back`() = runTest {
        val repository = openPaymentSheet()
        val screen = backgroundScope.launch { repository.purchaseCompleted.collect { awaitCancellation() } }
        runCurrent()
        googlePlay.updateError(BillingResponseCode.USER_CANCELED)
        runCurrent()

        screen.cancel()
        runCurrent()

        assertEquals(emptyList<String>(), collect(repository))
    }

    @Test
    fun `operators that stop the flow take their purchases`() = runTest {
        val repository = openPaymentSheet()
        googlePlay.update(purchase("a"), purchase("b"), purchase("c"), purchase("d"))

        assertEquals("a", repository.purchaseCompleted.first().short)
        assertEquals(listOf("b", "c"), repository.purchaseCompleted.take(2).toList().map { it.short })
        assertEquals(listOf("d"), collect(repository))
    }

    @Test
    fun `a pending purchase is not a success and arrives when it is paid`() = runTest {
        val repository = openPaymentSheet()
        val events = collect(repository)

        googlePlay.update(purchase("token", PurchaseState.PENDING))
        runCurrent()
        assertEquals(listOf("PENDING"), events)

        googlePlay.update(purchase("token"))
        runCurrent()
        assertEquals(listOf("PENDING", "token"), events)
    }

    @Test
    fun `a pending purchase that is paid while nobody listens waits`() = runTest {
        val repository = openPaymentSheet()
        googlePlay.update(purchase("token", PurchaseState.PENDING))
        googlePlay.update(purchase("token"))

        assertEquals(listOf("token"), collect(repository))
    }

    @Test
    fun `a purchase in an unknown state is not a success`() = runTest {
        val repository = openPaymentSheet()
        val events = collect(repository)

        googlePlay.update(purchase("token", PurchaseState.UNSPECIFIED_STATE))
        runCurrent()

        assertEquals(listOf("UNKNOWN"), events)
    }

    @Test
    fun `the old purchase is not a success while the new one is not paid`() = runTest {
        val repository = openPaymentSheet(isReplacement = true)
        val events = collect(repository)

        googlePlay.update(purchase("old token", productId = OLD_PRODUCT_ID, hasPendingUpdate = true))
        runCurrent()

        assertEquals(listOf("PENDING"), events)
    }

    @Test
    fun `a purchase outside the app arrives and does not end the payment sheet`() = runTest {
        val repository = openPaymentSheet()
        val events = collect(repository)

        googlePlay.update(purchase("outside", productId = "other"))
        googlePlay.update(purchase("outside pending", PurchaseState.PENDING, productId = "other"))
        googlePlay.updateError(BillingResponseCode.USER_CANCELED)
        runCurrent()

        assertEquals(listOf("outside", "USER_CANCELLED"), events)
    }

    @Test
    fun `a success without purchases is looked up`() = runTest {
        val repository = openPaymentSheet()
        val events = collect(repository)
        googlePlay.subscriptions = listOf(purchase("token"))

        googlePlay.updateWithoutPurchases()
        runCurrent()

        assertEquals(listOf("token"), events)
    }

    @Test
    fun `a success without any purchase is an error`() = runTest {
        val repository = openPaymentSheet()
        val events = collect(repository)

        googlePlay.updateWithoutPurchases()
        runCurrent()

        assertEquals(listOf("UNKNOWN"), events)
    }

    @Test
    fun `a success without purchases finds a purchase that is not paid yet`() = runTest {
        val repository = openPaymentSheet()
        val events = collect(repository)
        googlePlay.subscriptions = listOf(purchase("token", PurchaseState.PENDING))

        googlePlay.updateWithoutPurchases()
        runCurrent()

        assertEquals(listOf("PENDING"), events)
    }

    @Test
    fun `an exception while the purchase is looked up is an error and not a crash`() = runTest {
        val repository = openPaymentSheet()
        val events = collect(repository)
        val client = googlePlay.clients.last()
        every { client.queryPurchasesAsync(any<QueryPurchasesParams>(), any()) } throws SecurityException()

        googlePlay.updateWithoutPurchases()
        runCurrent()

        assertEquals(listOf("UNKNOWN"), events)
    }

    @Test
    fun `a purchase outside the app does not hide a payment sheet without a purchase`() = runTest {
        val repository = openPaymentSheet()
        val events = collect(repository)
        googlePlay.update(purchase("outside", productId = "other"))
        googlePlay.oneTimePurchases = listOf(purchase("outside pending", PurchaseState.PENDING, productId = "other"))

        googlePlay.updateWithoutPurchases()
        runCurrent()

        assertEquals(listOf("outside", "UNKNOWN"), events)
    }

    @Test
    fun `the old subscription does not hide a replacement without a purchase`() = runTest {
        val repository = openPaymentSheet(isReplacement = true)
        val events = collect(repository)
        googlePlay.subscriptions = listOf(purchase("old token", productId = OLD_PRODUCT_ID))

        googlePlay.updateWithoutPurchases()
        runCurrent()

        assertEquals(listOf("old token", "UNKNOWN"), events)
    }

    @Test
    fun `a deferred replacement comes with the old product`() = runTest {
        val repository = openPaymentSheet(isReplacement = true)
        val events = collect(repository)
        googlePlay.subscriptions = listOf(purchase("new token", productId = OLD_PRODUCT_ID))

        googlePlay.updateWithoutPurchases()
        runCurrent()

        assertEquals(listOf("new token"), events)
    }

    @Test
    fun `refresh brings the paid purchases that are not acknowledged`() = runTest {
        val repository = googlePlay.repository(this)
        googlePlay.oneTimePurchases = listOf(
            purchase("one-time"),
            purchase("pending", PurchaseState.PENDING),
            purchase("old one-time", acknowledged = true)
        )
        googlePlay.subscriptions = listOf(purchase("subscription"), purchase("old subscription", acknowledged = true))

        assertEquals(Response.Success(Unit), repository.refreshPurchases())

        assertEquals(listOf("one-time", "subscription"), collect(repository))
    }

    @Test
    fun `refresh brings a purchase once`() = runTest {
        val repository = openPaymentSheet()
        val events = collect(repository)
        googlePlay.subscriptions = listOf(purchase("token"))

        repository.refreshPurchases()
        googlePlay.update(purchase("token"))
        repository.refreshPurchases()
        runCurrent()

        assertEquals(listOf("token"), events)
        assertEquals(emptyList<String>(), collect(repository))
    }

    @Test
    fun `refresh brings a pending purchase after it is paid`() = runTest {
        val repository = googlePlay.repository(this)
        val events = collect(repository)
        googlePlay.oneTimePurchases = listOf(purchase("token", PurchaseState.PENDING))
        repository.refreshPurchases()
        runCurrent()
        assertEquals(emptyList<String>(), events)

        googlePlay.oneTimePurchases = listOf(purchase("token"))
        repository.refreshPurchases()
        runCurrent()

        assertEquals(listOf("token"), events)
    }

    @Test
    fun `refresh returns an error of one type and brings the purchases of the other`() = runTest {
        val repository = googlePlay.repository(this)
        googlePlay.oneTimePurchases = listOf(purchase("one-time"))
        googlePlay.subscriptionsCodes += BillingResponseCode.FEATURE_NOT_SUPPORTED

        assertEquals(PurchaseError.FEATURE_NOT_SUPPORTED, repository.refreshPurchases().typedError)

        assertEquals(listOf("one-time"), collect(repository))
    }

    @Test
    fun `an event has all about the purchase`() = runTest {
        val repository = openPaymentSheet()
        googlePlay.update(purchase("token", quantity = 3))

        val purchase = repository.purchaseCompleted.first().requireData()

        assertEquals(PRODUCT_ID, purchase.productId)
        assertEquals("order of token", purchase.orderId)
        assertEquals(PurchaseStateDomainModel.PURCHASED, purchase.state)
        assertEquals("account", purchase.obfuscatedAccountId)
        assertEquals(false, purchase.isAcknowledged)
        assertEquals(true, purchase.isAutoRenewing)
        assertEquals(3, purchase.quantity)
    }

    private suspend fun TestScope.openPaymentSheet(isReplacement: Boolean = false): PurchaseRepositoryImpl {
        googlePlay.products = listOf(subscription())
        val repository = googlePlay.repository(this)
        val replacement = SubscriptionReplacementDomainModel(
            oldProductId = OLD_PRODUCT_ID,
            oldPurchaseToken = "old token",
            replacementMode = SubscriptionReplacementModeTypeDomainModel.CHARGE_PRORATED_PRICE
        ).takeIf { isReplacement }

        repository.makePurchase(googlePlay.activity, SUBSCRIPTION, PRODUCT_ID, replacement).requireData()
        return repository
    }

    private fun TestScope.collect(repository: PurchaseRepositoryImpl): List<String> {
        val events = mutableListOf<String>()
        backgroundScope.launch { repository.purchaseCompleted.collect { events += it.short } }
        runCurrent()
        return events
    }
}