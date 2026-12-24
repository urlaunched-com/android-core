package com.urlaunched.android.purchase.domain.usecase

import com.urlaunched.android.common.response.Response
import com.urlaunched.android.purchase.domain.repository.PurchaseRepository

/** See [PurchaseRepository.billingSetup]. */
class BillingSetupUseCase(
    private val purchaseRepository: PurchaseRepository
) {
    suspend operator fun invoke(): Response<Unit> = purchaseRepository.billingSetup()
}