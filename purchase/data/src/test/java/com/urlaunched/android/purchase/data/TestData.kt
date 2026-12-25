package com.urlaunched.android.purchase.data

import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.ProductDetails.InstallmentPlanDetails
import com.android.billingclient.api.ProductDetails.PricingPhase
import com.android.billingclient.api.ProductDetails.RecurrenceMode
import com.android.billingclient.api.ProductDetails.SubscriptionOfferDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.Purchase.PurchaseState
import com.urlaunched.android.common.response.Response
import com.urlaunched.android.purchase.domain.errors.PurchaseError
import com.urlaunched.android.purchase.domain.errors.purchaseError
import com.urlaunched.android.purchase.models.domain.PurchaseDomainModel
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.assertTrue

internal const val PRODUCT_ID = "product"
internal const val OLD_PRODUCT_ID = "old product"

internal fun purchase(
    token: String,
    state: Int = PurchaseState.PURCHASED,
    productId: String = PRODUCT_ID,
    acknowledged: Boolean = false,
    hasPendingUpdate: Boolean = false,
    quantity: Int = 1
): Purchase = mockk {
    every { productsList } returns listOf(Purchase.Product(productId, quantity, true))
    every { purchaseToken } returns token
    every { orderId } returns "order of $token"
    every { purchaseState } returns state
    every { isAcknowledged } returns acknowledged
    every { accountIdentifiers } returns mockk { every { obfuscatedAccountId } returns "account" }
    every { pendingPurchaseUpdate } returns if (hasPendingUpdate) mockk() else null
}

internal fun oneTimeProduct(micros: Long = 4_990_000): ProductDetails = mockk {
    every { productId } returns PRODUCT_ID
    every { name } returns "Name"
    every { subscriptionOfferDetails } returns null
    every { oneTimePurchaseOfferDetails } returns mockk {
        every { formattedPrice } returns "$micros"
        every { priceAmountMicros } returns micros
        every { priceCurrencyCode } returns "EUR"
    }
}

internal fun subscription(vararg offers: SubscriptionOfferDetails = arrayOf(offer("first"))): ProductDetails = mockk {
    every { productId } returns PRODUCT_ID
    every { name } returns "Name"
    every { subscriptionOfferDetails } returns offers.toList()
    every { oneTimePurchaseOfferDetails } returns null
}

internal fun offer(
    token: String,
    vararg phases: PricingPhase = arrayOf(phase(9_990_000)),
    id: String? = null,
    tags: List<String> = emptyList(),
    installments: Pair<Int, Int>? = null
): SubscriptionOfferDetails = mockk {
    every { basePlanId } returns "base plan"
    every { offerId } returns id
    every { offerToken } returns token
    every { offerTags } returns tags
    every { pricingPhases } returns mockk { every { pricingPhaseList } returns phases.toList() }
    every { installmentPlanDetails } returns installments?.let { (first, next) ->
        mockk<InstallmentPlanDetails> {
            every { installmentPlanCommitmentPaymentsCount } returns first
            every { subsequentInstallmentPlanCommitmentPaymentsCount } returns next
        }
    }
}

internal fun phase(
    micros: Long,
    period: String = "P1M",
    cycles: Int = 0,
    recurrence: Int = if (cycles == 0) RecurrenceMode.INFINITE_RECURRING else RecurrenceMode.FINITE_RECURRING
): PricingPhase = mockk {
    every { formattedPrice } returns "$micros"
    every { priceAmountMicros } returns micros
    every { priceCurrencyCode } returns "EUR"
    every { billingPeriod } returns period
    every { billingCycleCount } returns cycles
    every { recurrenceMode } returns recurrence
}

internal fun <T : Any> Response<T>.requireData(): T {
    assertTrue("Not a success: $this", this is Response.Success)
    return (this as Response.Success).data
}

internal val Response<*>.typedError: PurchaseError? get() = (this as? Response.Error)?.error?.purchaseError

/** The token of a purchase or the error, to compare lists of events. */
internal val Response<PurchaseDomainModel>.short: String
    get() = when (this) {
        is Response.Success -> data.purchaseToken
        is Response.Error -> error.purchaseError.toString()
    }