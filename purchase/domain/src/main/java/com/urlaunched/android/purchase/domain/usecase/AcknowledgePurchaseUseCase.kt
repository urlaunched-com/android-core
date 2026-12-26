package com.urlaunched.android.purchase.domain.usecase

import com.urlaunched.android.purchase.domain.repository.PurchaseRepository
import com.urlaunched.android.purchase.models.domain.ExperimentalPurchaseApi

@ExperimentalPurchaseApi
class AcknowledgePurchaseUseCase(private val purchaseRepository: PurchaseRepository) {
    suspend operator fun invoke(purchaseToken: String) = purchaseRepository.acknowledgePurchase(purchaseToken)
}