package com.urlaunched.android.purchase.models.domain

/**
 * A product of Google Play that this user can buy.
 *
 * The price of a subscription is the recurring price of the first of its [subscriptionOffers], the one that is bought
 * when no offer token is given. A free trial or an introductory price is never shown as the price of the product, see
 * [SubscriptionOfferDomainModel].
 *
 * @property subscriptionOffers the base plans and offers this user is eligible for, empty for a one-time product.
 */
data class ProductDomainModel(
    val id: String,
    val name: String,
    val priceFormattedString: String,
    val priceAmountMicros: Long,
    val currencyIsoCode: String,
    val subscriptionOffers: List<SubscriptionOfferDomainModel> = emptyList()
) {
    /** The amount in units of the currency, for example to compare products. Show [priceFormattedString]. */
    val price: Double get() = priceAmountMicros / MICROS_IN_UNIT

    private companion object {
        private const val MICROS_IN_UNIT = 1_000_000.0
    }
}