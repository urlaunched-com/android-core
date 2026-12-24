package com.urlaunched.android.purchase.data.mappers

import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.ProductDetails.PricingPhase
import com.android.billingclient.api.ProductDetails.RecurrenceMode
import com.android.billingclient.api.ProductDetails.SubscriptionOfferDetails
import com.urlaunched.android.purchase.models.domain.InstallmentPlanDomainModel
import com.urlaunched.android.purchase.models.domain.IntroductoryPriceDomainModel
import com.urlaunched.android.purchase.models.domain.PriceDomainModel
import com.urlaunched.android.purchase.models.domain.ProductDomainModel
import com.urlaunched.android.purchase.models.domain.PurchaseTypeDomainModel
import com.urlaunched.android.purchase.models.domain.SubscriptionOfferDomainModel
import java.time.Period

internal fun ProductDetails.toDomainModel(productType: PurchaseTypeDomainModel): ProductDomainModel? =
    when (productType) {
        PurchaseTypeDomainModel.IN_APP_PURCHASE -> oneTimePurchaseOfferDetails?.let {
            toDomainModel(PriceDomainModel(it.formattedPrice, it.priceAmountMicros, it.priceCurrencyCode))
        }

        PurchaseTypeDomainModel.SUBSCRIPTION ->
            subscriptionOfferDetails
                ?.map { it.toDomainModel() }
                ?.takeIf { it.isNotEmpty() }
                ?.let { offers -> toDomainModel(offers.first().recurringPrice, offers) }
    }

private fun ProductDetails.toDomainModel(
    price: PriceDomainModel,
    subscriptionOffers: List<SubscriptionOfferDomainModel> = emptyList()
) = ProductDomainModel(
    id = productId,
    name = name,
    priceFormattedString = price.formattedString,
    priceAmountMicros = price.amountMicros,
    currencyIsoCode = price.currencyIsoCode,
    subscriptionOffers = subscriptionOffers
)

private fun SubscriptionOfferDetails.toDomainModel(): SubscriptionOfferDomainModel {
    val phases = pricingPhases.pricingPhaseList
    // The phases are in the order in which they are paid, the price of the base plan is the last one
    val recurringPhase = phases.last()
    val (freePhases, introductoryPhases) = phases.dropLast(1).partition { it.priceAmountMicros == 0L }

    return SubscriptionOfferDomainModel(
        basePlanId = basePlanId,
        offerId = offerId,
        offerToken = offerToken,
        offerTags = offerTags,
        recurringPrice = recurringPhase.toPrice(),
        billingPeriod = Period.parse(recurringPhase.billingPeriod),
        isAutoRenewing = recurringPhase.recurrenceMode != RecurrenceMode.NON_RECURRING,
        freeTrialPeriod = freePhases.firstOrNull()?.let {
            Period.parse(it.billingPeriod).multipliedBy(it.billingCycleCount.coerceAtLeast(1))
        },
        introductoryPrices = introductoryPhases.map {
            IntroductoryPriceDomainModel(
                price = it.toPrice(),
                billingPeriod = Period.parse(it.billingPeriod),
                billingCycleCount = it.billingCycleCount
            )
        },
        installmentPlan = installmentPlanDetails?.let {
            InstallmentPlanDomainModel(
                commitmentPaymentsCount = it.installmentPlanCommitmentPaymentsCount,
                subsequentCommitmentPaymentsCount = it.subsequentInstallmentPlanCommitmentPaymentsCount
            )
        }
    )
}

private fun PricingPhase.toPrice() = PriceDomainModel(formattedPrice, priceAmountMicros, priceCurrencyCode)