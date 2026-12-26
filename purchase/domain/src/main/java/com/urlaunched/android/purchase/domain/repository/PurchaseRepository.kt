package com.urlaunched.android.purchase.domain.repository

import android.app.Activity
import com.urlaunched.android.common.response.Response
import com.urlaunched.android.purchase.domain.errors.PurchaseError
import com.urlaunched.android.purchase.models.domain.ExperimentalPurchaseApi
import com.urlaunched.android.purchase.models.domain.ProductDomainModel
import com.urlaunched.android.purchase.models.domain.PurchaseDomainModel
import com.urlaunched.android.purchase.models.domain.PurchaseStateDomainModel
import com.urlaunched.android.purchase.models.domain.PurchaseTypeDomainModel
import com.urlaunched.android.purchase.models.domain.SubscriptionReplacementDomainModel
import kotlinx.coroutines.flow.Flow

/**
 * Purchases of Google Play.
 *
 * Every function connects to Google Play by itself and returns a failure as a [Response.Error] with the code of a
 * [PurchaseError]. Use one instance for the whole app.
 *
 * What an app has to do:
 * 1. Collect [purchaseCompleted] for as long as the process lives, send each purchase to the server and let the server
 * verify it, grant the product and acknowledge it.
 * 2. Call [refreshPurchases] each time the app comes to the front.
 * 3. Start a purchase with [makePurchase].
 * 4. Call [consumePurchase] for a product that can be bought again, after the server has granted it. If the app ends
 * between the two, the product is acknowledged but not consumed, and the user can not buy it again: [refreshPurchases]
 * does not bring it, so look for it with [getUserPurchases] and consume it.
 */
@ExperimentalPurchaseApi
interface PurchaseRepository {
    /**
     * Paid purchases, and the reasons why the payment sheet closed without one.
     *
     * A [Response.Success] is always a purchase in the state [PurchaseStateDomainModel.PURCHASED]. It comes from the
     * payment sheet, from a pending payment made later, from a purchase outside the app, or from [refreshPurchases]:
     * - All who collect at that moment get it.
     * - When nobody collects, it waits for the first one who does. Nobody after that one gets it.
     * - It counts as delivered when the collecting block has finished. A block that is cancelled in the middle, because
     * its screen was closed, or that ends with an exception, also with that of a time limit, gives the purchase back for
     * the next one, unless somebody else has finished it.
     * - One purchase comes once in the life of the process. When the server cannot be reached, try again or take the
     * purchase from [getUserPurchases] later. After a restart [refreshPurchases] brings it again until it is
     * acknowledged, so the server has to accept the same token twice.
     *
     * An operator with a buffer, for example `collectLatest` or `shareIn`, and `first` take a purchase at once: what is
     * cancelled or fails after them does not give the purchase back.
     *
     * A [Response.Error] is the end of the payment sheet that [makePurchase] opened: [PurchaseError.USER_CANCELLED],
     * [PurchaseError.PENDING] and others. Only those who collect at that moment get it, a screen opened later does not.
     * Collect it in a scope that is not stopped while the payment sheet covers the screen, for example that of a view
     * model.
     *
     * This is a [Flow] and not a `SharedFlow`, because a `SharedFlow` cannot tell whether a purchase has reached a
     * collector that is going away.
     */
    val purchaseCompleted: Flow<Response<PurchaseDomainModel>>

    /**
     * Connects to Google Play. Not required, it only makes the first call faster and shows early whether the user can
     * buy at all.
     */
    suspend fun billingSetup(): Response<Unit>

    /**
     * Opens the payment sheet.
     *
     * [Response.Success] means that the sheet is open, not that anything is paid: the result comes to
     * [purchaseCompleted]. [Response.Error] means that the sheet was not opened, and nothing comes to
     * [purchaseCompleted].
     *
     * @param subscriptionReplacementMode the subscription that the new one takes the place of. Without it the user has
     * and pays both, unless they are plans of the same product.
     * @param offerToken the token of an offer from [getProductsInfo]. Without it the first offer of the subscription
     * is bought, the one whose price the product shows.
     * @param obfuscatedAccountId an id of the user of the app, up to 64 characters, without personal data. Google Play
     * uses it against fraud and returns it with the purchase, so that the server knows whose purchase it is.
     */
    suspend fun makePurchase(
        activity: Activity,
        productType: PurchaseTypeDomainModel,
        productId: String,
        subscriptionReplacementMode: SubscriptionReplacementDomainModel? = null,
        offerToken: String? = null,
        obfuscatedAccountId: String? = null
    ): Response<Unit>

    /** The products with their prices for this user, without those that Google Play does not know. */
    suspend fun getProductsInfo(
        productIds: List<String>,
        productType: PurchaseTypeDomainModel
    ): Response<List<ProductDomainModel>>

    /**
     * The active subscriptions, or the one-time products that are not consumed, of the user of the device. Look at
     * [PurchaseDomainModel.state]: the list has purchases that are not paid yet.
     */
    suspend fun getUserPurchases(purchaseType: PurchaseTypeDomainModel): Response<List<PurchaseDomainModel>>

    /**
     * Sends the paid purchases that are not acknowledged and have not come yet to [purchaseCompleted]. This is how the
     * app learns about a purchase made or paid while it was closed.
     */
    suspend fun refreshPurchases(): Response<Unit>

    /**
     * Tells Google Play that the product is granted, for an app whose server does not do it. Call it only after the
     * purchase is verified. A purchase that is not paid yet is not acknowledged, the result is [PurchaseError.PENDING].
     */
    suspend fun acknowledgePurchase(purchaseToken: String): Response<Unit>

    /**
     * Uses up a one-time product, so that it can be bought again. Call it only after the purchase is verified and
     * granted.
     *
     * A subscription is never consumed, the result is [PurchaseError.NOT_OWNED]. After another error call it again, and
     * do not grant the product a second time.
     */
    suspend fun consumePurchase(purchaseToken: String): Response<Unit>
}