package com.urlaunched.android.purchase.domain.usecase

import com.urlaunched.android.common.response.Response
import com.urlaunched.android.purchase.domain.repository.PurchaseRepository
import com.urlaunched.android.purchase.models.domain.ExperimentalPurchaseApi
import com.urlaunched.android.purchase.models.domain.PurchaseDomainModel
import kotlinx.coroutines.flow.Flow

/** See [PurchaseRepository.purchaseCompleted]. */
@ExperimentalPurchaseApi
class GetOnPurchaseCompletedUseCase(
    private val purchaseRepository: PurchaseRepository
) {
    operator fun invoke(): Flow<Response<PurchaseDomainModel>> = purchaseRepository.purchaseCompleted
}