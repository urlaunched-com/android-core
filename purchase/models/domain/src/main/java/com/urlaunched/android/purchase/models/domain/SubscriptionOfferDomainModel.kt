package com.urlaunched.android.purchase.models.domain

import java.time.Period

/**
 * A base plan of a subscription, or an offer of a base plan.
 *
 * The user pays nothing for [freeTrialPeriod], then the [introductoryPrices] one after another, then [recurringPrice].
 *
 * @property offerId null for the base plan itself.
 * @property offerToken what to pass to `makePurchase` to buy exactly this offer.
 * @property offerTags the tags of the base plan and of the offer from the Play Console.
 * @property recurringPrice the price of the base plan for each [billingPeriod]. With an [installmentPlan] it is one
 * payment, not the sum of the commitment.
 * @property isAutoRenewing false for a prepaid plan: it is paid once and ends after [billingPeriod].
 * @property freeTrialPeriod null when the offer has no free trial.
 * @property introductoryPrices the lower prices before [recurringPrice], usually none or one.
 * @property installmentPlan null when the user does not commit to a number of payments.
 */
data class SubscriptionOfferDomainModel(
    val basePlanId: String,
    val offerId: String?,
    val offerToken: String,
    val offerTags: List<String>,
    val recurringPrice: PriceDomainModel,
    val billingPeriod: Period,
    val isAutoRenewing: Boolean,
    val freeTrialPeriod: Period?,
    val introductoryPrices: List<IntroductoryPriceDomainModel>,
    val installmentPlan: InstallmentPlanDomainModel?
)