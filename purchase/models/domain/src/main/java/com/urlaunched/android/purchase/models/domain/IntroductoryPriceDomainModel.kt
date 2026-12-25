package com.urlaunched.android.purchase.models.domain

import java.time.Period

/**
 * A lower price at the start of a subscription, paid [billingCycleCount] times, once for each [billingPeriod].
 */
data class IntroductoryPriceDomainModel(
    val price: PriceDomainModel,
    val billingPeriod: Period,
    val billingCycleCount: Int
)