package com.urlaunched.android.purchase.data.repository

import com.android.billingclient.api.BillingClient.BillingResponseCode
import com.android.billingclient.api.Purchase.PurchaseState
import com.urlaunched.android.common.response.Response
import com.urlaunched.android.purchase.data.FakeGooglePlay
import com.urlaunched.android.purchase.data.purchase
import com.urlaunched.android.purchase.data.requireData
import com.urlaunched.android.purchase.data.typedError
import com.urlaunched.android.purchase.domain.errors.PurchaseError
import com.urlaunched.android.purchase.models.domain.PurchaseStateDomainModel
import com.urlaunched.android.purchase.models.domain.PurchaseTypeDomainModel.IN_APP_PURCHASE
import com.urlaunched.android.purchase.models.domain.PurchaseTypeDomainModel.SUBSCRIPTION
import io.mockk.unmockkAll
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class OwnedPurchasesTest {
    private val googlePlay = FakeGooglePlay()

    @After
    fun tearDown() = unmockkAll()

    @Test
    fun `purchases come with their states`() = runTest {
        googlePlay.oneTimePurchases = listOf(
            purchase("paid"),
            purchase("pending", PurchaseState.PENDING),
            purchase("unknown", PurchaseState.UNSPECIFIED_STATE)
        )

        val purchases = googlePlay.repository(this).getUserPurchases(IN_APP_PURCHASE).requireData()

        assertEquals(
            listOf(
                "paid" to PurchaseStateDomainModel.PURCHASED,
                "pending" to PurchaseStateDomainModel.PENDING,
                "unknown" to PurchaseStateDomainModel.UNKNOWN
            ),
            purchases.map { it.purchaseToken to it.state }
        )
    }

    @Test
    fun `a failed query of purchases is an error and not an empty list`() = runTest {
        googlePlay.subscriptionsCodes += BillingResponseCode.SERVICE_UNAVAILABLE

        val response = googlePlay.repository(this).getUserPurchases(SUBSCRIPTION)

        assertEquals(PurchaseError.SERVICE_UNAVAILABLE, response.typedError)
    }

    @Test
    fun `nothing is consumed or acknowledged by itself`() = runTest {
        val repository = googlePlay.repository(this)
        backgroundScope.launch { repository.purchaseCompleted.collect {} }
        repository.billingSetup()
        googlePlay.oneTimePurchases = listOf(purchase("one-time"))
        googlePlay.subscriptions = listOf(purchase("subscription"))

        googlePlay.update(purchase("one-time"), purchase("subscription"))
        runCurrent()
        repository.refreshPurchases()
        runCurrent()

        assertEquals(emptyList<String>(), googlePlay.consumedTokens)
        assertEquals(emptyList<String>(), googlePlay.acknowledgedTokens)
    }

    @Test
    fun `a paid one-time product is consumed`() = runTest {
        googlePlay.oneTimePurchases = listOf(purchase("token"))

        assertEquals(Response.Success(Unit), googlePlay.repository(this).consumePurchase("token"))
        assertEquals(listOf("token"), googlePlay.consumedTokens)
    }

    @Test
    fun `a failed consumption is returned`() = runTest {
        googlePlay.oneTimePurchases = listOf(purchase("token"))
        googlePlay.consumeCodes += BillingResponseCode.NETWORK_ERROR

        assertEquals(PurchaseError.NETWORK, googlePlay.repository(this).consumePurchase("token").typedError)
    }

    @Test
    fun `a consumption whose answer is lost in a drop is a success`() = runTest {
        val repository = googlePlay.repository(this)
        googlePlay.oneTimePurchases = listOf(purchase("token"))
        googlePlay.consumeCodes += BillingResponseCode.SERVICE_DISCONNECTED
        googlePlay.consumeCodes += BillingResponseCode.ITEM_NOT_OWNED

        assertEquals(Response.Success(Unit), repository.consumePurchase("token"))
    }

    @Test
    fun `a consumption that Google Play refuses at once is an error`() = runTest {
        val repository = googlePlay.repository(this)
        googlePlay.oneTimePurchases = listOf(purchase("token"))
        googlePlay.consumeCodes += BillingResponseCode.ITEM_NOT_OWNED

        assertEquals(PurchaseError.NOT_OWNED, repository.consumePurchase("token").typedError)
    }

    @Test
    fun `a subscription is never consumed`() = runTest {
        googlePlay.subscriptions = listOf(purchase("subscription"))

        val response = googlePlay.repository(this).consumePurchase("subscription")

        assertEquals(PurchaseError.NOT_OWNED, response.typedError)
        assertEquals(emptyList<String>(), googlePlay.consumedTokens)
    }

    @Test
    fun `nothing is consumed when it is not known what it is`() = runTest {
        googlePlay.oneTimePurchasesCodes += BillingResponseCode.SERVICE_UNAVAILABLE

        val response = googlePlay.repository(this).consumePurchase("token")

        assertEquals(PurchaseError.SERVICE_UNAVAILABLE, response.typedError)
        assertEquals(emptyList<String>(), googlePlay.consumedTokens)
    }

    @Test
    fun `a pending purchase is neither consumed nor acknowledged`() = runTest {
        googlePlay.oneTimePurchases = listOf(purchase("token", PurchaseState.PENDING))
        val repository = googlePlay.repository(this)

        assertEquals(PurchaseError.PENDING, repository.consumePurchase("token").typedError)
        assertEquals(PurchaseError.PENDING, repository.acknowledgePurchase("token").typedError)
        assertEquals(emptyList<String>(), googlePlay.consumedTokens)
        assertEquals(emptyList<String>(), googlePlay.acknowledgedTokens)
    }

    @Test
    fun `one-time products and subscriptions are acknowledged`() = runTest {
        googlePlay.oneTimePurchases = listOf(purchase("one-time"))
        googlePlay.subscriptions = listOf(purchase("subscription"))
        val repository = googlePlay.repository(this)

        assertEquals(Response.Success(Unit), repository.acknowledgePurchase("one-time"))
        assertEquals(Response.Success(Unit), repository.acknowledgePurchase("subscription"))
        assertEquals(listOf("one-time", "subscription"), googlePlay.acknowledgedTokens)
    }

    @Test
    fun `an acknowledged purchase is not acknowledged again`() = runTest {
        googlePlay.subscriptions = listOf(purchase("token", acknowledged = true))

        assertEquals(Response.Success(Unit), googlePlay.repository(this).acknowledgePurchase("token"))
        assertEquals(emptyList<String>(), googlePlay.acknowledgedTokens)
    }

    @Test
    fun `a failed acknowledgement is returned`() = runTest {
        googlePlay.subscriptions = listOf(purchase("token"))
        googlePlay.acknowledgeCodes += BillingResponseCode.ERROR

        assertEquals(PurchaseError.UNKNOWN, googlePlay.repository(this).acknowledgePurchase("token").typedError)
    }

    @Test
    fun `an unknown token is not acknowledged`() = runTest {
        assertEquals(PurchaseError.NOT_OWNED, googlePlay.repository(this).acknowledgePurchase("token").typedError)
        assertEquals(emptyList<String>(), googlePlay.acknowledgedTokens)
    }

    @Test
    fun `the automatic mode consumes a one-time product after its delivery`() = runTest {
        val repository = googlePlay.repository(this, isAutoConsumeEnabled = true)
        repository.billingSetup()
        googlePlay.oneTimePurchases = listOf(purchase("token"))
        googlePlay.update(purchase("token"))
        repository.refreshPurchases()
        runCurrent()
        assertEquals(emptyList<String>(), googlePlay.consumedTokens)

        backgroundScope.launch { repository.purchaseCompleted.collect {} }
        runCurrent()

        assertEquals(listOf("token"), googlePlay.consumedTokens)
    }

    @Test
    fun `the automatic mode does not consume what a collector has not finished`() = runTest {
        val repository = googlePlay.repository(this, isAutoConsumeEnabled = true)
        googlePlay.oneTimePurchases = listOf(purchase("token"))
        val screen = backgroundScope.launch { repository.purchaseCompleted.collect { awaitCancellation() } }

        repository.refreshPurchases()
        runCurrent()
        screen.cancel()
        runCurrent()
        repository.refreshPurchases()
        runCurrent()

        assertEquals(emptyList<String>(), googlePlay.consumedTokens)
    }

    @Test
    fun `the automatic mode does not consume after a time limit in the block`() = runTest {
        val repository = googlePlay.repository(this, isAutoConsumeEnabled = true)
        googlePlay.oneTimePurchases = listOf(purchase("token"))
        backgroundScope.launch {
            repository.purchaseCompleted.collect { withTimeout(5_000) { awaitCancellation() } }
        }

        repository.refreshPurchases()
        advanceTimeBy(6_000)

        assertEquals(emptyList<String>(), googlePlay.consumedTokens)
    }

    @Test
    fun `the automatic mode consumes once for several collectors`() = runTest {
        val repository = googlePlay.repository(this, isAutoConsumeEnabled = true)
        googlePlay.oneTimePurchases = listOf(purchase("token"))
        repeat(2) { backgroundScope.launch { repository.purchaseCompleted.collect {} } }
        runCurrent()

        repository.refreshPurchases()
        runCurrent()

        assertEquals(listOf("token"), googlePlay.consumedTokens)
    }

    @Test
    fun `the automatic mode consumes what was acknowledged before a restart`() = runTest {
        googlePlay.oneTimePurchases = listOf(purchase("token", acknowledged = true))

        googlePlay.repository(this, isAutoConsumeEnabled = true).refreshPurchases()

        assertEquals(listOf("token"), googlePlay.consumedTokens)
    }

    @Test
    fun `the automatic mode never consumes a subscription`() = runTest {
        val repository = googlePlay.repository(this, isAutoConsumeEnabled = true)
        backgroundScope.launch { repository.purchaseCompleted.collect {} }
        googlePlay.subscriptions = listOf(purchase("new"), purchase("old", acknowledged = true))

        repository.refreshPurchases()
        runCurrent()
        repository.refreshPurchases()
        runCurrent()

        assertEquals(emptyList<String>(), googlePlay.consumedTokens)
    }

    @Test
    fun `the automatic mode repeats a failed consumption at the next refresh`() = runTest {
        val repository = googlePlay.repository(this, isAutoConsumeEnabled = true)
        backgroundScope.launch { repository.purchaseCompleted.collect {} }
        googlePlay.oneTimePurchases = listOf(purchase("token"))
        googlePlay.consumeCodes += BillingResponseCode.NETWORK_ERROR

        repository.refreshPurchases()
        runCurrent()
        assertEquals(listOf("token"), googlePlay.consumedTokens)

        repository.refreshPurchases()
        runCurrent()
        assertEquals(listOf("token", "token"), googlePlay.consumedTokens)
    }
}