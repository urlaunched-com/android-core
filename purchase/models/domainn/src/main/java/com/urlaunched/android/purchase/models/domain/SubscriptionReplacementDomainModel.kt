package com.urlaunched.android.purchase.models.domain

/**
 * The subscription that a new one takes the place of.
 *
 * @property oldProductId the product of the old purchase, the same as the new one when only the base plan changes.
 */
data class SubscriptionReplacementDomainModel(
    val oldProductId: String,
    val oldPurchaseToken: String,
    val replacementMode: SubscriptionReplacementModeTypeDomainModel
)