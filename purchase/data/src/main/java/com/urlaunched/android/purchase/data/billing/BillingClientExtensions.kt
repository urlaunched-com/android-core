package com.urlaunched.android.purchase.data.billing

import com.android.billingclient.api.AcknowledgePurchaseParams
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.ConsumeParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import kotlinx.coroutines.CompletableDeferred

// The same functions of billing-ktx need the Kotlin version it was built with, also in the apps

internal suspend fun BillingClient.awaitProducts(
    params: QueryProductDetailsParams
): Pair<BillingResult, List<ProductDetails>> = awaitAnswer { onAnswer ->
    queryProductDetailsAsync(params) { result, products -> onAnswer(result to products.productDetailsList) }
}

internal suspend fun BillingClient.awaitPurchases(params: QueryPurchasesParams): Pair<BillingResult, List<Purchase>> =
    awaitAnswer { onAnswer ->
        queryPurchasesAsync(params) { result, purchases -> onAnswer(result to purchases) }
    }

internal suspend fun BillingClient.awaitAcknowledgement(params: AcknowledgePurchaseParams): Pair<BillingResult, Unit> =
    awaitAnswer { onAnswer ->
        acknowledgePurchase(params) { result -> onAnswer(result to Unit) }
    }

internal suspend fun BillingClient.awaitConsumption(params: ConsumeParams): Pair<BillingResult, Unit> =
    awaitAnswer { onAnswer ->
        consumeAsync(params) { result, _ -> onAnswer(result to Unit) }
    }

private suspend fun <T> awaitAnswer(request: (onAnswer: (T) -> Unit) -> Unit): T {
    val answer = CompletableDeferred<T>()
    request { answer.complete(it) }
    return answer.await()
}