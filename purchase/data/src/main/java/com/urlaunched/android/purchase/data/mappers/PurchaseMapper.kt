package com.urlaunched.android.purchase.data.mappers

import com.android.billingclient.api.BillingClient.ProductType
import com.android.billingclient.api.BillingFlowParams.ProductDetailsParams.SubscriptionProductReplacementParams.ReplacementMode
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.Purchase.PurchaseState
import com.urlaunched.android.purchase.models.domain.PurchaseDomainModel
import com.urlaunched.android.purchase.models.domain.PurchaseStateDomainModel
import com.urlaunched.android.purchase.models.domain.PurchaseTypeDomainModel
import com.urlaunched.android.purchase.models.domain.SubscriptionReplacementModeTypeDomainModel

internal fun Purchase.toDomainModel() = PurchaseDomainModel(
    productIds = productsList.map { it.productId },
    purchaseToken = purchaseToken,
    orderId = orderId,
    state = when (purchaseState) {
        PurchaseState.PURCHASED -> PurchaseStateDomainModel.PURCHASED
        PurchaseState.PENDING -> PurchaseStateDomainModel.PENDING
        else -> PurchaseStateDomainModel.UNKNOWN
    },
    isAcknowledged = isAcknowledged,
    quantity = productsList.firstOrNull()?.quantity ?: 1,
    isAutoRenewing = productsList.any { it.isAutoRenewing == true },
    obfuscatedAccountId = accountIdentifiers?.obfuscatedAccountId
)

internal fun PurchaseTypeDomainModel.toBillingType(): String = when (this) {
    PurchaseTypeDomainModel.IN_APP_PURCHASE -> ProductType.INAPP
    PurchaseTypeDomainModel.SUBSCRIPTION -> ProductType.SUBS
}

// The numbers differ from those of SubscriptionUpdateParams.ReplacementMode
internal fun SubscriptionReplacementModeTypeDomainModel.toBillingType(): Int = when (this) {
    SubscriptionReplacementModeTypeDomainModel.WITH_TIME_PRORATION -> ReplacementMode.WITH_TIME_PRORATION
    SubscriptionReplacementModeTypeDomainModel.CHARGE_PRORATED_PRICE -> ReplacementMode.CHARGE_PRORATED_PRICE
    SubscriptionReplacementModeTypeDomainModel.CHARGE_FULL_PRICE -> ReplacementMode.CHARGE_FULL_PRICE
    SubscriptionReplacementModeTypeDomainModel.WITHOUT_PRORATION -> ReplacementMode.WITHOUT_PRORATION
    SubscriptionReplacementModeTypeDomainModel.DEFERRED -> ReplacementMode.DEFERRED
}