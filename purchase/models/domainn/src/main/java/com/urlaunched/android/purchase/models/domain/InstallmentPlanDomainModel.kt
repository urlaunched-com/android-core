package com.urlaunched.android.purchase.models.domain

/**
 * The number of payments a user commits to.
 *
 * @property commitmentPaymentsCount payments of the first commitment.
 * @property subsequentCommitmentPaymentsCount payments of each commitment after it, 0 when the subscription then renews
 * without a commitment.
 */
data class InstallmentPlanDomainModel(val commitmentPaymentsCount: Int, val subsequentCommitmentPaymentsCount: Int)