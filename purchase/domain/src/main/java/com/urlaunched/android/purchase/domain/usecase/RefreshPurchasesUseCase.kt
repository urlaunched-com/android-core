package com.urlaunched.android.purchase.domain.usecase

import com.urlaunched.android.common.response.Response
import com.urlaunched.android.purchase.domain.repository.PurchaseRepository
import com.urlaunched.android.purchase.models.domain.ExperimentalPurchaseApi

/** See [PurchaseRepository.refreshPurchases]. */
@ExperimentalPurchaseApi
class RefreshPurchasesUseCase(private val purchaseRepository: PurchaseRepository) {
    suspend operator fun invoke(): Response<Unit> = purchaseRepository.refreshPurchases()
}