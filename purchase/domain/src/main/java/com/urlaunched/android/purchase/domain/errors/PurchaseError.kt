package com.urlaunched.android.purchase.domain.errors

import com.urlaunched.android.common.response.ErrorCodes
import com.urlaunched.android.common.response.ErrorData

/**
 * Why a purchase or a call of Google Play did not succeed. [code] is the code of the [ErrorData] in the response, its
 * message is a text for the log and not for the user.
 */
enum class PurchaseError(val code: Int) {
    /** The user closed the payment sheet. Usually nothing has to be shown. */
    USER_CANCELLED(1101),

    /**
     * The user has the product already. Take it from `PurchaseRepository.getUserPurchases` and grant it if it is not
     * granted, a product that can be bought again needs `consumePurchase` then. `refreshPurchases` is not enough: it
     * does not bring a purchase that is acknowledged.
     */
    ALREADY_OWNED(1102),

    /** There is no purchase with this token, or it is not a one-time product where only that one is allowed. */
    NOT_OWNED(1103),

    /** No connection to the internet, trying again later can help. */
    NETWORK(ErrorCodes.INTERNET_CONNECTION_ERROR),

    /** Google Play does not answer now, trying again later can help. */
    SERVICE_UNAVAILABLE(1104),

    /** The user cannot buy on this device: no Google account, an old Google Play or a country without billing. */
    BILLING_UNAVAILABLE(1105),

    /** The product or the offer does not exist or this user cannot buy it. */
    ITEM_UNAVAILABLE(1106),

    /** The app called Google Play in a wrong way. */
    DEVELOPER_ERROR(1107),

    /** The installed Google Play does not support the call. */
    FEATURE_NOT_SUPPORTED(1108),

    /** The payment method of the user has not enough money. */
    PAYMENT_DECLINED(1109),

    /** The user does not meet the conditions of the offer. */
    OFFER_NOT_ELIGIBLE(1110),

    /** The user has not paid yet. The purchase arrives as a success when the payment is made. */
    PENDING(1111),
    UNKNOWN(ErrorCodes.UNKNOWN_ERROR);

    companion object {
        fun fromCode(code: Int?): PurchaseError? = entries.find { it.code == code }
    }
}

/** The typed error, null when the code is not one of [PurchaseError]. */
val ErrorData.purchaseError: PurchaseError?
    get() = PurchaseError.fromCode(code)