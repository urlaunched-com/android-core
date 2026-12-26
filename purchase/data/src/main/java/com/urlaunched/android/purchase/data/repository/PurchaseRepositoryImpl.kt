package com.urlaunched.android.purchase.data.repository

import android.app.Activity
import android.content.Context
import com.android.billingclient.api.AcknowledgePurchaseParams
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClient.BillingResponseCode
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingFlowParams.ProductDetailsParams
import com.android.billingclient.api.BillingFlowParams.ProductDetailsParams.SubscriptionProductReplacementParams
import com.android.billingclient.api.BillingFlowParams.SubscriptionUpdateParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.ConsumeParams
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.Purchase.PurchaseState
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import com.urlaunched.android.common.response.ErrorData
import com.urlaunched.android.common.response.Response
import com.urlaunched.android.common.response.flatMap
import com.urlaunched.android.common.response.getOrNull
import com.urlaunched.android.common.response.mapError
import com.urlaunched.android.purchase.data.billing.BillingConnection
import com.urlaunched.android.purchase.data.billing.PurchaseEvents
import com.urlaunched.android.purchase.data.billing.awaitAcknowledgement
import com.urlaunched.android.purchase.data.billing.awaitConsumption
import com.urlaunched.android.purchase.data.billing.awaitProducts
import com.urlaunched.android.purchase.data.billing.awaitPurchases
import com.urlaunched.android.purchase.data.mappers.toBillingType
import com.urlaunched.android.purchase.data.mappers.toDomainModel
import com.urlaunched.android.purchase.data.mappers.toErrorData
import com.urlaunched.android.purchase.data.mappers.toResponse
import com.urlaunched.android.purchase.domain.errors.PurchaseError
import com.urlaunched.android.purchase.domain.errors.purchaseError
import com.urlaunched.android.purchase.domain.repository.PurchaseRepository
import com.urlaunched.android.purchase.models.domain.ExperimentalPurchaseApi
import com.urlaunched.android.purchase.models.domain.ProductDomainModel
import com.urlaunched.android.purchase.models.domain.PurchaseDomainModel
import com.urlaunched.android.purchase.models.domain.PurchaseStateDomainModel
import com.urlaunched.android.purchase.models.domain.PurchaseTypeDomainModel
import com.urlaunched.android.purchase.models.domain.SubscriptionReplacementDomainModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Singleton

/**
 * Create it once for the whole app: every instance has its own connection and its own [purchaseCompleted].
 */
@ExperimentalPurchaseApi
@Singleton
class PurchaseRepositoryImpl internal constructor(
    context: Context,
    private val isAutoConsumeEnabled: Boolean,
    connectionTimeoutMillis: Long,
    ioDispatcher: CoroutineDispatcher,
    private val mainDispatcher: CoroutineDispatcher
) : PurchaseRepository {
    private val applicationContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + ioDispatcher)
    private val connection = BillingConnection(scope, connectionTimeoutMillis, ::createClient)
    private val purchaseEvents = PurchaseEvents(onFirstDelivery = ::onPurchaseDelivered)

    // An offer token of a price that is on the screen, when a new query returns other tokens
    private val loadedProducts = ConcurrentHashMap<String, ProductDetails>()

    @Volatile
    private var paymentSheet: PaymentSheet? = null

    override val purchaseCompleted: Flow<Response<PurchaseDomainModel>> = purchaseEvents.events

    /**
     * @param isAutoConsumeEnabled consumes every one-time product by itself, as soon as a collector of
     * [purchaseCompleted] has finished with the purchase. Only for an app in which all one-time products can be bought
     * again and no server verifies them: when granting fails after that, the user has paid for nothing. Off by default,
     * the app calls [consumePurchase].
     * @param connectionTimeoutMillis how long one attempt to connect to Google Play may take.
     */
    constructor(
        context: Context,
        isAutoConsumeEnabled: Boolean = false,
        connectionTimeoutMillis: Long = DEFAULT_CONNECTION_TIMEOUT_MILLIS
    ) : this(context, isAutoConsumeEnabled, connectionTimeoutMillis, Dispatchers.IO, Dispatchers.Main)

    override suspend fun billingSetup(): Response<Unit> = catchErrors { connection.open() }

    override suspend fun makePurchase(
        activity: Activity,
        productType: PurchaseTypeDomainModel,
        productId: String,
        subscriptionReplacementMode: SubscriptionReplacementDomainModel?,
        offerToken: String?,
        obfuscatedAccountId: String?
    ): Response<Unit> = catchErrors {
        // Not the products from getProductsInfo: with an old answer the payment sheet can fail
        queryProducts(listOf(productId), productType).flatMap { products ->
            val product = products.find { it.productId == productId }
            val offer = when {
                productType == PurchaseTypeDomainModel.IN_APP_PURCHASE -> product?.let { Offer(it, token = null) }
                offerToken == null -> product?.firstOffer()
                else -> listOfNotNull(product, loadedProducts[productId])
                    .find { it.hasOffer(offerToken) }
                    ?.let { Offer(it, offerToken) }
            }

            if (offer == null) {
                PurchaseError.ITEM_UNAVAILABLE.toResponse("Google Play has no such product or offer: $productId")
            } else {
                openPaymentSheet(activity, offer, subscriptionReplacementMode, obfuscatedAccountId)
            }
        }
    }

    override suspend fun getProductsInfo(
        productIds: List<String>,
        productType: PurchaseTypeDomainModel
    ): Response<List<ProductDomainModel>> = catchErrors {
        queryProducts(productIds, productType).flatMap { products ->
            products.associateByTo(loadedProducts) { it.productId }
            Response.Success(products.mapNotNull { it.toDomainModel(productType) })
        }
    }

    override suspend fun getUserPurchases(purchaseType: PurchaseTypeDomainModel): Response<List<PurchaseDomainModel>> =
        catchErrors {
            queryPurchases(purchaseType).flatMap { purchases ->
                Response.Success(purchases.map { it.toDomainModel() })
            }
        }

    override suspend fun refreshPurchases(): Response<Unit> = catchErrors {
        val responses = ALL_PURCHASE_TYPES.map { purchaseType ->
            queryPurchases(purchaseType).flatMap { purchases ->
                purchases.filter { it.purchaseState == PurchaseState.PURCHASED }.forEach { purchase ->
                    if (isAutoConsumeEnabled && purchaseType == PurchaseTypeDomainModel.IN_APP_PURCHASE) {
                        consumeGranted(purchase)
                    }
                    if (!purchase.isAcknowledged) {
                        purchaseEvents.announce(purchase.toDomainModel())
                    }
                }
                Response.Success(Unit)
            }
        }
        // One type can fail and the purchases of the other still arrive
        responses.find { it is Response.Error } ?: Response.Success(Unit)
    }

    override suspend fun acknowledgePurchase(purchaseToken: String): Response<Unit> = catchErrors {
        withPaidPurchase(purchaseToken, ALL_PURCHASE_TYPES) { purchase ->
            if (purchase.isAcknowledged) {
                Response.Success(Unit)
            } else {
                val params = AcknowledgePurchaseParams.newBuilder().setPurchaseToken(purchaseToken).build()
                connection.call { client -> client.awaitAcknowledgement(params) }
            }
        }
    }

    override suspend fun consumePurchase(purchaseToken: String): Response<Unit> = catchErrors {
        // Google Play does not say of which type a purchase is, so a subscription is recognised by not being here
        withPaidPurchase(purchaseToken, listOf(PurchaseTypeDomainModel.IN_APP_PURCHASE)) {
            val params = ConsumeParams.newBuilder().setPurchaseToken(purchaseToken).build()
            var requestsCount = 0
            val response = connection.call { client ->
                requestsCount++
                client.awaitConsumption(params)
            }
            // The first request has worked and only its answer was lost
            val isConsumedBefore = requestsCount > 1 && response.isNotOwned()
            if (isConsumedBefore) Response.Success(Unit) else response
        }
    }

    private fun createClient(): BillingClient = BillingClient.newBuilder(applicationContext)
        .setListener(::onPurchasesUpdated)
        .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
        .build()

    private suspend fun queryProducts(
        productIds: List<String>,
        productType: PurchaseTypeDomainModel
    ): Response<List<ProductDetails>> {
        // The builder throws for an empty list
        if (productIds.isEmpty()) return Response.Success(emptyList())

        val products = productIds.map {
            QueryProductDetailsParams.Product.newBuilder()
                .setProductId(it)
                .setProductType(productType.toBillingType())
                .build()
        }
        val params = QueryProductDetailsParams.newBuilder().setProductList(products).build()

        return connection.call { client -> client.awaitProducts(params) }
    }

    private suspend fun queryPurchases(purchaseType: PurchaseTypeDomainModel): Response<List<Purchase>> {
        val params = QueryPurchasesParams.newBuilder().setProductType(purchaseType.toBillingType()).build()
        return connection.call { client -> client.awaitPurchases(params) }
    }

    private suspend fun openPaymentSheet(
        activity: Activity,
        offer: Offer,
        replacement: SubscriptionReplacementDomainModel?,
        obfuscatedAccountId: String?
    ): Response<Unit> {
        val productParams = ProductDetailsParams.newBuilder().setProductDetails(offer.product)
        offer.token?.let { productParams.setOfferToken(it) }

        val flowParams = BillingFlowParams.newBuilder()
        obfuscatedAccountId?.let { flowParams.setObfuscatedAccountId(it) }

        if (replacement != null) {
            productParams.setSubscriptionProductReplacementParams(
                SubscriptionProductReplacementParams.newBuilder()
                    .setOldProductId(replacement.oldProductId)
                    .setReplacementMode(replacement.replacementMode.toBillingType())
                    .build()
            )
            flowParams.setSubscriptionUpdateParams(
                SubscriptionUpdateParams.newBuilder().setOldPurchaseToken(replacement.oldPurchaseToken).build()
            )
        }
        flowParams.setProductDetailsParamsList(listOf(productParams.build()))

        return connection.call { client ->
            withContext(mainDispatcher) {
                val announcedBefore = purchaseEvents.announced.size
                val result = client.launchBillingFlow(activity, flowParams.build())
                if (result.responseCode == BillingResponseCode.OK) {
                    paymentSheet = PaymentSheet(
                        productIds = setOfNotNull(offer.product.productId, replacement?.oldProductId),
                        oldPurchaseToken = replacement?.oldPurchaseToken,
                        announcedBefore = announcedBefore
                    )
                } else {
                    paymentSheet?.let { it.failedLaunchCodes += result.responseCode }
                }
                result to Unit
            }
        }
    }

    private fun onPurchasesUpdated(result: BillingResult, purchases: List<Purchase>?) {
        val sheet = paymentSheet

        if (result.responseCode != BillingResponseCode.OK) {
            // Google Play also reports a payment sheet that it could not open, makePurchase has returned that error.
            // Another sheet can be open at that moment
            if (sheet != null && !sheet.failedLaunchCodes.remove(result.responseCode)) {
                paymentSheet = null
                purchaseEvents.announce(result.toErrorData())
            }
            return
        }

        purchases.orEmpty().forEach { purchase ->
            val isFromSheet = sheet != null && purchase.productsList.any { it.productId in sheet.productIds }
            if (isFromSheet) {
                paymentSheet = null
            }
            // With a pending update this is the old purchase, returned again while the new one is not paid
            if (purchase.purchaseState == PurchaseState.PURCHASED && purchase.pendingPurchaseUpdate == null) {
                purchaseEvents.announce(purchase.toDomainModel())
            } else if (isFromSheet) {
                purchaseEvents.announce(purchase.unpaidError())
            }
        }

        if (purchases.isNullOrEmpty() && sheet != null) {
            paymentSheet = null
            scope.launch { findPurchaseOf(sheet) }
        }
    }

    /** The payment sheet closed without an error, but Google Play did not say what was bought. */
    private suspend fun findPurchaseOf(sheet: PaymentSheet) {
        val response = refreshPurchases()
        if (purchaseEvents.announced.drop(sheet.announcedBefore).any(sheet::isPurchaseOf)) return

        val isPending = ALL_PURCHASE_TYPES
            .flatMap { getUserPurchases(it).getOrNull().orEmpty() }
            .any { it.state == PurchaseStateDomainModel.PENDING && sheet.isPurchaseOf(it) }
        purchaseEvents.announce(
            when {
                isPending -> ErrorData(PurchaseError.PENDING.code, UNPAID_MESSAGE)
                response is Response.Error -> response.error
                else -> ErrorData(PurchaseError.UNKNOWN.code, "No purchase after the payment")
            }
        )
    }

    private fun onPurchaseDelivered(purchase: PurchaseDomainModel) {
        if (isAutoConsumeEnabled) {
            // A failed call is repeated by refreshPurchases
            scope.launch { consumePurchase(purchase.purchaseToken) }
        }
    }

    /** Repeats a consumption that has failed. A purchase that no collector has finished with is not granted yet. */
    private suspend fun consumeGranted(purchase: Purchase) {
        if (purchase.isAcknowledged || purchaseEvents.isDelivered(purchase.purchaseToken)) {
            consumePurchase(purchase.purchaseToken)
        }
    }

    private suspend fun withPaidPurchase(
        purchaseToken: String,
        purchaseTypes: List<PurchaseTypeDomainModel>,
        block: suspend (Purchase) -> Response<Unit>
    ): Response<Unit> {
        purchaseTypes.forEach { purchaseType ->
            val purchases = when (val response = queryPurchases(purchaseType)) {
                is Response.Error -> return response.mapError()
                is Response.Success -> response.data
            }
            val purchase = purchases.find { it.purchaseToken == purchaseToken } ?: return@forEach

            return if (purchase.purchaseState == PurchaseState.PURCHASED) {
                block(purchase)
            } else {
                Response.Error(purchase.unpaidError())
            }
        }
        return PurchaseError.NOT_OWNED.toResponse("No such purchase among $purchaseTypes")
    }

    private fun Response<Unit>.isNotOwned(): Boolean =
        this is Response.Error && error.purchaseError == PurchaseError.NOT_OWNED

    private fun Purchase.unpaidError(): ErrorData {
        val isUnknown = purchaseState == PurchaseState.UNSPECIFIED_STATE
        val error = if (isUnknown) PurchaseError.UNKNOWN else PurchaseError.PENDING
        return ErrorData(code = error.code, message = UNPAID_MESSAGE)
    }

    private fun ProductDetails.firstOffer(): Offer? =
        subscriptionOfferDetails?.firstOrNull()?.let { Offer(this, it.offerToken) }

    private fun ProductDetails.hasOffer(offerToken: String): Boolean =
        subscriptionOfferDetails.orEmpty().any { it.offerToken == offerToken }

    private inline fun <T : Any> catchErrors(block: () -> Response<T>): Response<T> = try {
        block()
    } catch (exception: CancellationException) {
        throw exception
    } catch (exception: IllegalArgumentException) {
        PurchaseError.DEVELOPER_ERROR.toResponse(exception.message)
    } catch (exception: Exception) {
        PurchaseError.UNKNOWN.toResponse(exception.message)
    }

    private class Offer(val product: ProductDetails, val token: String?)

    private class PaymentSheet(
        val productIds: Set<String>,
        val oldPurchaseToken: String?,
        val announcedBefore: Int
    ) {
        /** Of the launches while this sheet was open. The billing library reports each to the listener a moment later. */
        val failedLaunchCodes = mutableListOf<Int>()

        /** The new purchase has the old product until the next renewal when the replacement is deferred. */
        fun isPurchaseOf(purchase: PurchaseDomainModel): Boolean =
            purchase.purchaseToken != oldPurchaseToken && purchase.productIds.any { it in productIds }
    }

    private companion object {
        private const val DEFAULT_CONNECTION_TIMEOUT_MILLIS = 10_000L
        private const val UNPAID_MESSAGE = "The purchase is not paid yet"

        // One-time products first: an old Google Play without subscriptions returns an error for them
        val ALL_PURCHASE_TYPES =
            listOf(PurchaseTypeDomainModel.IN_APP_PURCHASE, PurchaseTypeDomainModel.SUBSCRIPTION)
    }
}