package com.urlaunched.android.purchase.data.repository

import com.android.billingclient.api.BillingClient.BillingResponseCode
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.ProductDetails.RecurrenceMode
import com.urlaunched.android.common.response.ErrorCodes
import com.urlaunched.android.common.response.Response
import com.urlaunched.android.purchase.data.FakeGooglePlay
import com.urlaunched.android.purchase.data.PRODUCT_ID
import com.urlaunched.android.purchase.data.offer
import com.urlaunched.android.purchase.data.oneTimeProduct
import com.urlaunched.android.purchase.data.phase
import com.urlaunched.android.purchase.data.requireData
import com.urlaunched.android.purchase.data.subscription
import com.urlaunched.android.purchase.data.typedError
import com.urlaunched.android.purchase.domain.errors.PurchaseError
import com.urlaunched.android.purchase.models.domain.InstallmentPlanDomainModel
import com.urlaunched.android.purchase.models.domain.IntroductoryPriceDomainModel
import com.urlaunched.android.purchase.models.domain.PriceDomainModel
import com.urlaunched.android.purchase.models.domain.ProductDomainModel
import com.urlaunched.android.purchase.models.domain.PurchaseTypeDomainModel
import com.urlaunched.android.purchase.models.domain.PurchaseTypeDomainModel.IN_APP_PURCHASE
import com.urlaunched.android.purchase.models.domain.PurchaseTypeDomainModel.SUBSCRIPTION
import com.urlaunched.android.purchase.models.domain.SubscriptionOfferDomainModel
import io.mockk.unmockkAll
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Period

class ProductsTest {
    private val googlePlay = FakeGooglePlay()

    @After
    fun tearDown() = unmockkAll()

    @Test
    fun `the price of a subscription is not its free trial`() = runTest {
        val product = load(subscription(offer("trial", phase(0, "P1W", cycles = 1), phase(9_990_000))))

        assertEquals("9990000", product.priceFormattedString)
        assertEquals(9_990_000L, product.priceAmountMicros)
        assertEquals(9.99, product.price, 0.0)
        assertEquals("EUR", product.currencyIsoCode)
        assertEquals(
            SubscriptionOfferDomainModel(
                basePlanId = "base plan",
                offerId = null,
                offerToken = "trial",
                offerTags = emptyList(),
                recurringPrice = euro(9_990_000),
                billingPeriod = Period.ofMonths(1),
                isAutoRenewing = true,
                freeTrialPeriod = Period.ofWeeks(1),
                introductoryPrices = emptyList(),
                installmentPlan = null
            ),
            product.subscriptionOffers.single()
        )
    }

    @Test
    fun `a trial and an introductory price are separate from the recurring price`() = runTest {
        val offer = loadOffer(phase(0, "P3D", cycles = 1), phase(1_990_000, cycles = 3), phase(9_990_000, "P1Y"))

        assertEquals(Period.ofDays(3), offer.freeTrialPeriod)
        assertEquals(
            listOf(IntroductoryPriceDomainModel(euro(1_990_000), Period.ofMonths(1), billingCycleCount = 3)),
            offer.introductoryPrices
        )
        assertEquals(euro(9_990_000), offer.recurringPrice)
        assertEquals(Period.ofYears(1), offer.billingPeriod)
    }

    @Test
    fun `an introductory price without a trial is not the recurring price`() = runTest {
        val offer = loadOffer(phase(1_990_000, cycles = 1), phase(9_990_000))

        assertNull(offer.freeTrialPeriod)
        assertEquals(euro(1_990_000), offer.introductoryPrices.single().price)
        assertEquals(euro(9_990_000), offer.recurringPrice)
    }

    @Test
    fun `two introductory prices stay in their order`() = runTest {
        val offer = loadOffer(phase(990_000, cycles = 1), phase(4_990_000, cycles = 2), phase(9_990_000))

        assertEquals(listOf(euro(990_000), euro(4_990_000)), offer.introductoryPrices.map { it.price })
    }

    @Test
    fun `a trial with a mixed period keeps all of it`() = runTest {
        val offer = loadOffer(phase(0, "P2W3D", cycles = 1), phase(9_990_000))

        assertEquals(Period.ofDays(17), offer.freeTrialPeriod)
    }

    @Test
    fun `a trial of several cycles lasts for all of them`() = runTest {
        val offer = loadOffer(phase(0, "P1W", cycles = 2), phase(9_990_000))

        assertEquals(Period.ofWeeks(2), offer.freeTrialPeriod)
    }

    @Test
    fun `a base plan has neither a trial nor an introductory price`() = runTest {
        val offer = loadOffer(phase(9_990_000))

        assertNull(offer.freeTrialPeriod)
        assertEquals(emptyList<Any>(), offer.introductoryPrices)
        assertNull(offer.installmentPlan)
    }

    @Test
    fun `a prepaid plan does not renew`() = runTest {
        val offer = loadOffer(phase(9_990_000, recurrence = RecurrenceMode.NON_RECURRING))

        assertEquals(euro(9_990_000), offer.recurringPrice)
        assertEquals(false, offer.isAutoRenewing)
    }

    @Test
    fun `an installment plan shows one payment and the commitment`() = runTest {
        val product = load(subscription(offer("installments", phase(9_990_000), installments = 12 to 6)))
        val offer = product.subscriptionOffers.single()

        assertEquals(euro(9_990_000), offer.recurringPrice)
        assertEquals(InstallmentPlanDomainModel(12, 6), offer.installmentPlan)
        assertEquals(true, offer.isAutoRenewing)
    }

    @Test
    fun `all offers come with their tokens and tags and the first one gives the price`() = runTest {
        val product = load(
            subscription(
                offer("offer token", phase(0, cycles = 1), phase(9_990_000), id = "offer", tags = listOf("a", "b")),
                offer("plan token", phase(4_990_000))
            )
        )

        assertEquals(listOf("offer token", "plan token"), product.subscriptionOffers.map { it.offerToken })
        assertEquals(listOf("offer", null), product.subscriptionOffers.map { it.offerId })
        assertEquals(listOf(listOf("a", "b"), emptyList()), product.subscriptionOffers.map { it.offerTags })
        assertEquals(9_990_000L, product.priceAmountMicros)
    }

    @Test
    fun `a one-time product has a price and no offers`() = runTest {
        assertEquals(
            ProductDomainModel(PRODUCT_ID, "Name", "4990000", 4_990_000, "EUR"),
            load(oneTimeProduct(4_990_000), IN_APP_PURCHASE)
        )
    }

    @Test
    fun `a failed query is an error and not an empty list`() = runTest {
        googlePlay.productsCodes += BillingResponseCode.NETWORK_ERROR

        val response = googlePlay.repository(this).getProductsInfo(listOf(PRODUCT_ID), SUBSCRIPTION)

        assertEquals(PurchaseError.NETWORK, response.typedError)
        // The code that apps know from the other modules
        assertEquals(ErrorCodes.INTERNET_CONNECTION_ERROR, (response as Response.Error).error.code)
    }

    @Test
    fun `no ids need no request`() = runTest {
        val response = googlePlay.repository(this).getProductsInfo(emptyList(), SUBSCRIPTION)

        assertEquals(Response.Success(emptyList<Any>()), response)
        assertEquals(0, googlePlay.productRequests)
    }

    private suspend fun TestScope.load(
        product: ProductDetails,
        type: PurchaseTypeDomainModel = SUBSCRIPTION
    ): ProductDomainModel {
        googlePlay.products = listOf(product)
        return googlePlay.repository(this).getProductsInfo(listOf(PRODUCT_ID), type).requireData().single()
    }

    private suspend fun TestScope.loadOffer(vararg phases: ProductDetails.PricingPhase) =
        load(subscription(offer("token", *phases))).subscriptionOffers.single()

    private fun euro(micros: Long) = PriceDomainModel("$micros", micros, "EUR")
}