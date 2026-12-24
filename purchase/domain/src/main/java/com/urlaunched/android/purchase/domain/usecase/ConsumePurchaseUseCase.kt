package com.urlaunched.android.purchase.domain.usecase

import com.urlaunched.android.common.response.Response
import com.urlaunched.android.purchase.domain.repository.PurchaseRepository

/** See [PurchaseRepository.consumePurchase]. */
class ConsumePurchaseUseCase(private val purchaseRepository: PurchaseRepository) {
    suspend operator fun invoke(purchaseToken: String): Response<Unit> =
        purchaseRepository.consumePurchase(purchaseToken)
}