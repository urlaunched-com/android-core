package com.urlaunched.android.purchase.domain.usecase

import com.urlaunched.android.common.response.Response
import com.urlaunched.android.purchase.domain.repository.PurchaseRepository
import com.urlaunched.android.purchase.models.domain.ExperimentalPurchaseApi

/** See [PurchaseRepository.consumePurchase]. */
@ExperimentalPurchaseApi
class ConsumePurchaseUseCase(private val purchaseRepository: PurchaseRepository) {
    suspend operator fun invoke(purchaseToken: String): Response<Unit> =
        purchaseRepository.consumePurchase(purchaseToken)
}