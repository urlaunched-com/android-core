package com.urlaunched.android.purchase.models.domain

/**
 * A price as Google Play returns it.
 *
 * @property formattedString the price with its currency sign, in the format of the user's country: show this one.
 * @property amountMicros the amount in millionths of the currency unit, 9.99 is 9_990_000: calculate with this one.
 * @property currencyIsoCode ISO 4217 code of the currency.
 */
data class PriceDomainModel(val formattedString: String, val amountMicros: Long, val currencyIsoCode: String)