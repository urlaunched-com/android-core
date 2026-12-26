package com.urlaunched.android.purchase.domain.usecase

import android.app.Activity
import com.urlaunched.android.common.response.Response
import com.urlaunched.android.purchase.domain.repository.PurchaseRepository
import com.urlaunched.android.purchase.models.domain.ExperimentalPurchaseApi
import com.urlaunched.android.purchase.models.domain.PurchaseTypeDomainModel
import com.urlaunched.android.purchase.models.domain.SubscriptionReplacementDomainModel

/** See [PurchaseRepository.makePurchase]. */
@ExperimentalPurchaseApi
class MakePurchaseUseCase(
    private val purchaseRepository: PurchaseRepository
) {
    suspend operator fun invoke(
        activity: Activity,
        productType: PurchaseTypeDomainModel,
        productId: String,
        subscriptionReplacementMode: SubscriptionReplacementDomainModel? = null,
        offerToken: String? = null,
        obfuscatedAccountId: String? = null
    ): Response<Unit> = purchaseRepository.makePurchase(
        activity = activity,
        productType = productType,
        productId = productId,
        subscriptionReplacementMode = subscriptionReplacementMode,
        offerToken = offerToken,
        obfuscatedAccountId = obfuscatedAccountId
    )
}