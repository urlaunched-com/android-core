package com.urlaunched.android.purchase.models.domain

/**
 * A purchase of the user of this device.
 *
 * @property productIds the products bought together, one unless it is a subscription with add-ons.
 * @property isAcknowledged false until the server or the app tells Google Play that the product is granted. Google Play
 * gives the money back when this does not happen in three days.
 * @property isAutoRenewing false for a one-time product and for a subscription that ends after the paid period.
 * @property obfuscatedAccountId the account id that was given to `makePurchase`.
 */
data class PurchaseDomainModel(
    val productIds: List<String>,
    val purchaseToken: String,
    val orderId: String?,
    val state: PurchaseStateDomainModel,
    val isAcknowledged: Boolean,
    val quantity: Int = 1,
    val isAutoRenewing: Boolean = false,
    val obfuscatedAccountId: String? = null
) {
    val productId: String? get() = productIds.firstOrNull()
}