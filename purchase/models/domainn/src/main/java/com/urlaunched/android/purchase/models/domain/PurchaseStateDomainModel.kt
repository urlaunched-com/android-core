package com.urlaunched.android.purchase.models.domain

/**
 * Only [PURCHASED] is paid. Never unlock anything for [PENDING] or [UNKNOWN].
 */
enum class PurchaseStateDomainModel {
    PURCHASED,

    /** The user chose a way to pay that takes time, for example cash in a shop, and has not paid yet. */
    PENDING,
    UNKNOWN
}