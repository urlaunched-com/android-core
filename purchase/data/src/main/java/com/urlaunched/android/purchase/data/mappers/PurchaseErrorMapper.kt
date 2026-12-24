package com.urlaunched.android.purchase.data.mappers

import com.android.billingclient.api.BillingClient.BillingResponseCode
import com.android.billingclient.api.BillingClient.OnPurchasesUpdatedSubResponseCode
import com.android.billingclient.api.BillingResult
import com.urlaunched.android.common.response.ErrorData
import com.urlaunched.android.common.response.Response
import com.urlaunched.android.purchase.domain.errors.PurchaseError

internal fun BillingResult.toErrorData() =
    ErrorData(code = toPurchaseError().code, message = "Google Play answered $responseCode: $debugMessage")

internal fun <T : Any> PurchaseError.toResponse(message: String?): Response<T> =
    Response.Error(ErrorData(code = code, message = message))

@Suppress("DEPRECATION")
private fun BillingResult.toPurchaseError(): PurchaseError = when (onPurchasesUpdatedSubResponseCode) {
    OnPurchasesUpdatedSubResponseCode.PAYMENT_DECLINED_DUE_TO_INSUFFICIENT_FUNDS -> PurchaseError.PAYMENT_DECLINED
    OnPurchasesUpdatedSubResponseCode.USER_INELIGIBLE -> PurchaseError.OFFER_NOT_ELIGIBLE
    else -> when (responseCode) {
        BillingResponseCode.USER_CANCELED -> PurchaseError.USER_CANCELLED
        BillingResponseCode.ITEM_ALREADY_OWNED -> PurchaseError.ALREADY_OWNED
        BillingResponseCode.ITEM_NOT_OWNED -> PurchaseError.NOT_OWNED
        BillingResponseCode.NETWORK_ERROR -> PurchaseError.NETWORK
        BillingResponseCode.SERVICE_UNAVAILABLE,
        BillingResponseCode.SERVICE_DISCONNECTED,
        BillingResponseCode.SERVICE_TIMEOUT -> PurchaseError.SERVICE_UNAVAILABLE

        BillingResponseCode.BILLING_UNAVAILABLE -> PurchaseError.BILLING_UNAVAILABLE
        BillingResponseCode.ITEM_UNAVAILABLE -> PurchaseError.ITEM_UNAVAILABLE
        BillingResponseCode.DEVELOPER_ERROR -> PurchaseError.DEVELOPER_ERROR
        BillingResponseCode.FEATURE_NOT_SUPPORTED -> PurchaseError.FEATURE_NOT_SUPPORTED
        else -> PurchaseError.UNKNOWN
    }
}