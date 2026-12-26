package com.urlaunched.android.purchase.models.domain

enum class SubscriptionReplacementModeTypeDomainModel {
    WITH_TIME_PRORATION,
    CHARGE_PRORATED_PRICE,
    CHARGE_FULL_PRICE,
    WITHOUT_PRORATION,

    /**
     * The new subscription starts at the next renewal. The purchase comes at once with a new token, but until the renewal
     * with the OLD product: do not grant the new product before Google Play returns it for this token.
     */
    DEFERRED
}