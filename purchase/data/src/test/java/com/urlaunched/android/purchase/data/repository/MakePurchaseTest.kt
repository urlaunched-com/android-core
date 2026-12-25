package com.urlaunched.android.purchase.data.repository

import com.android.billingclient.api.BillingClient.BillingResponseCode
import com.android.billingclient.api.BillingFlowParams.ProductDetailsParams.SubscriptionProductReplacementParams.ReplacementMode
import com.urlaunched.android.common.response.Response
import com.urlaunched.android.purchase.data.FakeGooglePlay
import com.urlaunched.android.purchase.data.FakeGooglePlay.Launch
import com.urlaunched.android.purchase.data.OLD_PRODUCT_ID
import com.urlaunched.android.purchase.data.PRODUCT_ID
import com.urlaunched.android.purchase.data.offer
import com.urlaunched.android.purchase.data.oneTimeProduct
import com.urlaunched.android.purchase.data.short
import com.urlaunched.android.purchase.data.subscription
import com.urlaunched.android.purchase.data.typedError
import com.urlaunched.android.purchase.domain.errors.PurchaseError
import com.urlaunched.android.purchase.models.domain.PurchaseTypeDomainModel.IN_APP_PURCHASE
import com.urlaunched.android.purchase.models.domain.PurchaseTypeDomainModel.SUBSCRIPTION
import com.urlaunched.android.purchase.models.domain.SubscriptionReplacementDomainModel
import com.urlaunched.android.purchase.models.domain.SubscriptionReplacementModeTypeDomainModel
import io.mockk.unmockkAll
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Runnable
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import kotlin.coroutines.CoroutineContext

@OptIn(ExperimentalCoroutinesApi::class)
class MakePurchaseTest {
    private val googlePlay = FakeGooglePlay()

    @After
    fun tearDown() = unmockkAll()

    @Test
    fun `a subscription is bought with its first offer`() = runTest {
        val product = subscription(offer("first"), offer("second"))
        googlePlay.products = listOf(product)

        val response = googlePlay.repository(this).makePurchase(googlePlay.activity, SUBSCRIPTION, PRODUCT_ID)

        assertEquals(Response.Success(Unit), response)
        assertEquals(listOf(Launch(product, offerToken = "first")), googlePlay.launches)
    }

    @Test
    fun `a subscription is bought with the given offer and account`() = runTest {
        val product = subscription(offer("first"), offer("second"))
        googlePlay.products = listOf(product)

        googlePlay.repository(this).makePurchase(
            activity = googlePlay.activity,
            productType = SUBSCRIPTION,
            productId = PRODUCT_ID,
            offerToken = "second",
            obfuscatedAccountId = "account"
        )

        assertEquals(
            listOf(Launch(product, offerToken = "second", obfuscatedAccountId = "account")),
            googlePlay.launches
        )
    }

    @Test
    fun `a one-time product is bought without an offer`() = runTest {
        val product = oneTimeProduct()
        googlePlay.products = listOf(product)

        googlePlay.repository(this).makePurchase(googlePlay.activity, IN_APP_PURCHASE, PRODUCT_ID)

        assertEquals(listOf(Launch(product)), googlePlay.launches)
    }

    @Test
    fun `an offer from the loaded products can be bought when a new query returns other tokens`() = runTest {
        val repository = googlePlay.repository(this)
        val shown = subscription(offer("shown"))
        googlePlay.products = listOf(shown)
        repository.getProductsInfo(listOf(PRODUCT_ID), SUBSCRIPTION)
        googlePlay.products = listOf(subscription(offer("new")))

        repository.makePurchase(googlePlay.activity, SUBSCRIPTION, PRODUCT_ID, offerToken = "shown")

        assertEquals(listOf(Launch(shown, offerToken = "shown")), googlePlay.launches)
    }

    @Test
    fun `an unknown offer is not replaced by another one`() = runTest {
        googlePlay.products = listOf(subscription(offer("first")))

        val response = googlePlay.repository(this)
            .makePurchase(googlePlay.activity, SUBSCRIPTION, PRODUCT_ID, offerToken = "unknown")

        assertEquals(PurchaseError.ITEM_UNAVAILABLE, response.typedError)
        assertEquals(emptyList<Launch>(), googlePlay.launches)
    }

    @Test
    fun `an unknown product is an error`() = runTest {
        val repository = googlePlay.repository(this)

        listOf(SUBSCRIPTION, IN_APP_PURCHASE).forEach { type ->
            val response = repository.makePurchase(googlePlay.activity, type, PRODUCT_ID)
            assertEquals(PurchaseError.ITEM_UNAVAILABLE, response.typedError)
        }
    }

    @Test
    fun `a failed query of the product is returned`() = runTest {
        googlePlay.productsCodes += BillingResponseCode.NETWORK_ERROR

        val response = googlePlay.repository(this).makePurchase(googlePlay.activity, SUBSCRIPTION, PRODUCT_ID)

        assertEquals(PurchaseError.NETWORK, response.typedError)
    }

    @Test
    fun `a failed launch is returned and does not come as an event`() = runTest {
        googlePlay.products = listOf(subscription())
        googlePlay.launchCodes += BillingResponseCode.ITEM_ALREADY_OWNED
        val repository = googlePlay.repository(this)
        val events = mutableListOf<String>()
        backgroundScope.launch { repository.purchaseCompleted.collect { events += it.short } }
        runCurrent()

        // The billing library tells its listener too, before it returns or later
        googlePlay.onLaunch = { googlePlay.updateError(BillingResponseCode.ITEM_ALREADY_OWNED) }
        val response = repository.makePurchase(googlePlay.activity, SUBSCRIPTION, PRODUCT_ID)
        googlePlay.updateError(BillingResponseCode.ITEM_ALREADY_OWNED)
        runCurrent()

        assertEquals(PurchaseError.ALREADY_OWNED, response.typedError)
        assertEquals(emptyList<String>(), events)
    }

    @Test
    fun `a failed launch beside an open payment sheet does not end it`() = runTest {
        googlePlay.products = listOf(subscription())
        val repository = googlePlay.repository(this)
        val events = mutableListOf<String>()
        backgroundScope.launch { repository.purchaseCompleted.collect { events += it.short } }
        repository.makePurchase(googlePlay.activity, SUBSCRIPTION, PRODUCT_ID)

        googlePlay.launchCodes += BillingResponseCode.DEVELOPER_ERROR
        val response = repository.makePurchase(googlePlay.activity, SUBSCRIPTION, PRODUCT_ID)
        googlePlay.updateError(BillingResponseCode.DEVELOPER_ERROR)
        runCurrent()
        assertEquals(PurchaseError.DEVELOPER_ERROR, response.typedError)
        assertEquals(emptyList<String>(), events)

        // The same code again is the end of the open sheet
        googlePlay.updateError(BillingResponseCode.DEVELOPER_ERROR)
        runCurrent()
        assertEquals(listOf("DEVELOPER_ERROR"), events)
    }

    @Test
    fun `every launch error is typed`() = runTest {
        googlePlay.products = listOf(subscription())
        val repository = googlePlay.repository(this)

        mapOf(
            BillingResponseCode.USER_CANCELED to PurchaseError.USER_CANCELLED,
            BillingResponseCode.SERVICE_UNAVAILABLE to PurchaseError.SERVICE_UNAVAILABLE,
            BillingResponseCode.BILLING_UNAVAILABLE to PurchaseError.BILLING_UNAVAILABLE,
            BillingResponseCode.ITEM_UNAVAILABLE to PurchaseError.ITEM_UNAVAILABLE,
            BillingResponseCode.DEVELOPER_ERROR to PurchaseError.DEVELOPER_ERROR,
            BillingResponseCode.ERROR to PurchaseError.UNKNOWN,
            BillingResponseCode.ITEM_ALREADY_OWNED to PurchaseError.ALREADY_OWNED,
            BillingResponseCode.ITEM_NOT_OWNED to PurchaseError.NOT_OWNED,
            BillingResponseCode.NETWORK_ERROR to PurchaseError.NETWORK,
            BillingResponseCode.FEATURE_NOT_SUPPORTED to PurchaseError.FEATURE_NOT_SUPPORTED
        ).forEach { (code, error) ->
            googlePlay.launchCodes += code
            val response = repository.makePurchase(googlePlay.activity, SUBSCRIPTION, PRODUCT_ID)
            assertEquals(error, response.typedError)
        }
    }

    @Test
    fun `a launch that meets a drop is repeated`() = runTest {
        googlePlay.products = listOf(subscription())
        googlePlay.launchCodes += BillingResponseCode.SERVICE_DISCONNECTED

        val response = googlePlay.repository(this).makePurchase(googlePlay.activity, SUBSCRIPTION, PRODUCT_ID)

        assertEquals(Response.Success(Unit), response)
        assertEquals(1, googlePlay.launches.size)
    }

    @Test
    fun `a subscription is replaced with every mode`() = runTest {
        val product = subscription()
        googlePlay.products = listOf(product)
        val repository = googlePlay.repository(this)

        // The numbers of SubscriptionUpdateParams.ReplacementMode are others for the last two
        val modes = mapOf(
            SubscriptionReplacementModeTypeDomainModel.WITH_TIME_PRORATION to ReplacementMode.WITH_TIME_PRORATION,
            SubscriptionReplacementModeTypeDomainModel.CHARGE_PRORATED_PRICE to ReplacementMode.CHARGE_PRORATED_PRICE,
            SubscriptionReplacementModeTypeDomainModel.WITHOUT_PRORATION to ReplacementMode.WITHOUT_PRORATION,
            SubscriptionReplacementModeTypeDomainModel.CHARGE_FULL_PRICE to ReplacementMode.CHARGE_FULL_PRICE,
            SubscriptionReplacementModeTypeDomainModel.DEFERRED to ReplacementMode.DEFERRED
        )
        assertEquals(SubscriptionReplacementModeTypeDomainModel.entries.toSet(), modes.keys)

        modes.forEach { (mode, billingMode) ->
            googlePlay.launches.clear()
            repository.makePurchase(
                activity = googlePlay.activity,
                productType = SUBSCRIPTION,
                productId = PRODUCT_ID,
                subscriptionReplacementMode = SubscriptionReplacementDomainModel(OLD_PRODUCT_ID, "old token", mode)
            )
            assertEquals(
                listOf(
                    Launch(
                        product = product,
                        offerToken = "first",
                        oldProductId = OLD_PRODUCT_ID,
                        oldPurchaseToken = "old token",
                        replacementMode = billingMode
                    )
                ),
                googlePlay.launches
            )
        }
    }

    @Test
    fun `wrong parameters are a developer error`() = runTest {
        googlePlay.products = listOf(subscription())

        val response = googlePlay.repository(this).makePurchase(
            activity = googlePlay.activity,
            productType = SUBSCRIPTION,
            productId = PRODUCT_ID,
            subscriptionReplacementMode = SubscriptionReplacementDomainModel(
                oldProductId = OLD_PRODUCT_ID,
                oldPurchaseToken = "",
                replacementMode = SubscriptionReplacementModeTypeDomainModel.DEFERRED
            )
        )

        assertEquals(PurchaseError.DEVELOPER_ERROR, response.typedError)
        assertEquals(emptyList<Launch>(), googlePlay.launches)
    }

    @Test
    fun `the payment sheet opens on the main thread`() = runTest {
        googlePlay.products = listOf(subscription())
        val testDispatcher = StandardTestDispatcher(testScheduler)
        var isMainRunning = false
        val mainDispatcher = object : CoroutineDispatcher() {
            override fun dispatch(context: CoroutineContext, block: Runnable) = testDispatcher.dispatch(context) {
                isMainRunning = true
                block.run()
                isMainRunning = false
            }
        }
        var isOpenedOnMain = false
        googlePlay.onLaunch = { isOpenedOnMain = isMainRunning }

        googlePlay.repository(this, mainDispatcher = mainDispatcher)
            .makePurchase(googlePlay.activity, SUBSCRIPTION, PRODUCT_ID)

        assertTrue(isOpenedOnMain)
    }

    @Test
    fun `a cancelled caller opens no payment sheet`() = runTest {
        googlePlay.products = listOf(subscription())
        googlePlay.setupCode = null
        val repository = googlePlay.repository(this)

        val purchase = async { repository.makePurchase(googlePlay.activity, SUBSCRIPTION, PRODUCT_ID) }
        runCurrent()
        purchase.cancel()
        googlePlay.finishSetup()
        runCurrent()

        assertTrue(purchase.isCancelled)
        assertEquals(emptyList<Launch>(), googlePlay.launches)
    }

    @Test
    fun `a cancellation is not turned into an error`() = runTest {
        googlePlay.products = listOf(subscription())
        googlePlay.onLaunch = { throw CancellationException("cancelled") }

        try {
            val response = googlePlay.repository(this).makePurchase(googlePlay.activity, SUBSCRIPTION, PRODUCT_ID)
            fail("$response")
        } catch (exception: CancellationException) {
            assertEquals("cancelled", exception.message)
        }
    }
}