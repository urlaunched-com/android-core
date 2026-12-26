package com.urlaunched.android.purchase.data

import android.app.Activity
import android.content.Context
import com.android.billingclient.api.AcknowledgePurchaseParams
import com.android.billingclient.api.AcknowledgePurchaseResponseListener
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClient.BillingResponseCode
import com.android.billingclient.api.BillingClient.ConnectionState
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingFlowParams.ProductDetailsParams
import com.android.billingclient.api.BillingFlowParams.ProductDetailsParams.SubscriptionProductReplacementParams
import com.android.billingclient.api.BillingFlowParams.SubscriptionUpdateParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.ConsumeParams
import com.android.billingclient.api.ConsumeResponseListener
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.ProductDetailsResponseListener
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.PurchasesResponseListener
import com.android.billingclient.api.PurchasesUpdatedListener
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import com.urlaunched.android.purchase.data.repository.PurchaseRepositoryImpl
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope

/**
 * Google Play behind mocked billing clients. The properties are what it answers and what it was asked for.
 */
internal class FakeGooglePlay {
    val applicationContext = mockk<Context>()
    val activity = mockk<Activity>()

    val clients = mutableListOf<BillingClient>()
    val clientContexts = mutableListOf<Context>()
    val endedClients = mutableListOf<BillingClient>()
    var connectionsStarted = 0
    var isConnected = false

    /** What the setup answers, null when Google Play does not answer. */
    var setupCode: Int? = BillingResponseCode.OK
    private val stateListeners = mutableListOf<BillingClientStateListener>()
    private lateinit var purchasesListener: PurchasesUpdatedListener

    var products = listOf<ProductDetails>()
    var oneTimePurchases = listOf<Purchase>()
    var subscriptions = listOf<Purchase>()

    /** The answers to the next requests, OK when there are no more of them. */
    val productsCodes = ArrayDeque<Int>()
    val oneTimePurchasesCodes = ArrayDeque<Int>()
    val subscriptionsCodes = ArrayDeque<Int>()
    val launchCodes = ArrayDeque<Int>()
    val consumeCodes = ArrayDeque<Int>()
    val acknowledgeCodes = ArrayDeque<Int>()

    var productRequests = 0
    val launches = mutableListOf<Launch>()
    val consumedTokens = mutableListOf<String>()
    val acknowledgedTokens = mutableListOf<String>()
    var onLaunch: () -> Unit = {}

    init {
        every { activity.applicationContext } returns applicationContext
        every { applicationContext.applicationContext } returns applicationContext
        mockClientBuilder()
        mockFlowParams()
        mockPurchasesParams()
    }

    fun repository(
        testScope: TestScope,
        isAutoConsumeEnabled: Boolean = false,
        dispatcher: CoroutineDispatcher = StandardTestDispatcher(testScope.testScheduler),
        mainDispatcher: CoroutineDispatcher = dispatcher
    ) = PurchaseRepositoryImpl(
        context = activity,
        isAutoConsumeEnabled = isAutoConsumeEnabled,
        connectionTimeoutMillis = TIMEOUT_MILLIS,
        ioDispatcher = dispatcher,
        mainDispatcher = mainDispatcher
    )

    fun finishSetup(code: Int = BillingResponseCode.OK) {
        isConnected = code == BillingResponseCode.OK
        stateListeners.last().onBillingSetupFinished(result(code))
    }

    fun dropConnection() {
        isConnected = false
        stateListeners.last().onBillingServiceDisconnected()
    }

    fun update(vararg purchases: Purchase) =
        purchasesListener.onPurchasesUpdated(result(BillingResponseCode.OK), purchases.toList())

    fun updateWithoutPurchases() = purchasesListener.onPurchasesUpdated(result(BillingResponseCode.OK), null)

    fun updateError(code: Int, subCode: Int = 0) = purchasesListener.onPurchasesUpdated(result(code, subCode), null)

    private fun result(code: Int, subCode: Int = 0): BillingResult = BillingResult.newBuilder()
        .setResponseCode(code)
        .setOnPurchasesUpdatedSubResponseCode(subCode)
        .setDebugMessage("debug message")
        .build()

    private fun nextResult(codes: ArrayDeque<Int>): BillingResult {
        val code = codes.removeFirstOrNull() ?: BillingResponseCode.OK
        if (code == BillingResponseCode.SERVICE_DISCONNECTED) isConnected = false
        return result(code)
    }

    private fun mockClientBuilder() {
        mockkStatic(BillingClient::class)
        every { BillingClient.newBuilder(any()) } answers {
            clientContexts += firstArg<Context>()
            mockk<BillingClient.Builder> {
                every { setListener(any()) } answers {
                    purchasesListener = firstArg()
                    this@mockk
                }
                every { enablePendingPurchases(any()) } returns this@mockk
                every { build() } answers { client().also { clients += it } }
            }
        }
    }

    private fun client(): BillingClient {
        val client = mockk<BillingClient>()
        every { client.connectionState } answers {
            if (isConnected && clients.last() === client) ConnectionState.CONNECTED else ConnectionState.DISCONNECTED
        }
        every { client.endConnection() } answers { endedClients += client }
        every { client.startConnection(any()) } answers {
            check(client !in endedClients) { "An ended client cannot be started" }
            connectionsStarted++
            stateListeners += firstArg<BillingClientStateListener>()
            setupCode?.let(::finishSetup)
        }
        every { client.queryProductDetailsAsync(any<QueryProductDetailsParams>(), any()) } answers {
            productRequests++
            val result = nextResult(productsCodes)
            val found = products.takeIf { result.responseCode == BillingResponseCode.OK }.orEmpty()
            secondArg<ProductDetailsResponseListener>()
                .onProductDetailsResponse(result, mockk { every { productDetailsList } returns found })
        }
        every { client.queryPurchasesAsync(any<QueryPurchasesParams>(), any()) } answers {
            val isOneTime = firstArg<QueryPurchasesParams>().toString() == BillingClient.ProductType.INAPP
            val result = nextResult(if (isOneTime) oneTimePurchasesCodes else subscriptionsCodes)
            val found = (if (isOneTime) oneTimePurchases else subscriptions)
                .takeIf { result.responseCode == BillingResponseCode.OK }
                .orEmpty()
            secondArg<PurchasesResponseListener>().onQueryPurchasesResponse(result, found)
        }
        every { client.launchBillingFlow(any(), any()) } answers {
            onLaunch()
            nextResult(launchCodes).also {
                if (it.responseCode == BillingResponseCode.OK) launches += launch
            }
        }
        every { client.consumeAsync(any(), any()) } answers {
            val token = firstArg<ConsumeParams>().purchaseToken
            consumedTokens += token
            secondArg<ConsumeResponseListener>().onConsumeResponse(nextResult(consumeCodes), token)
        }
        every { client.acknowledgePurchase(any(), any()) } answers {
            acknowledgedTokens += firstArg<AcknowledgePurchaseParams>().purchaseToken
            secondArg<AcknowledgePurchaseResponseListener>()
                .onAcknowledgePurchaseResponse(nextResult(acknowledgeCodes))
        }
        return client
    }

    // The real builders need classes of Android
    private var launch = Launch()

    private fun mockFlowParams() {
        mockkStatic(
            BillingFlowParams::class,
            ProductDetailsParams::class,
            SubscriptionProductReplacementParams::class,
            SubscriptionUpdateParams::class
        )
        every { ProductDetailsParams.newBuilder() } answers {
            launch = Launch()
            mockk {
                every { setProductDetails(any()) } answers {
                    launch = launch.copy(product = firstArg())
                    this@mockk
                }
                every { setOfferToken(any()) } answers {
                    require(firstArg<String>().isNotEmpty()) { "offerToken can not be empty" }
                    launch = launch.copy(offerToken = firstArg())
                    this@mockk
                }
                every { setSubscriptionProductReplacementParams(any()) } returns this@mockk
                every { build() } returns mockk()
            }
        }
        every { SubscriptionProductReplacementParams.newBuilder() } answers {
            mockk {
                every { setOldProductId(any()) } answers {
                    launch = launch.copy(oldProductId = firstArg())
                    this@mockk
                }
                every { setReplacementMode(any()) } answers {
                    launch = launch.copy(replacementMode = firstArg())
                    this@mockk
                }
                every { build() } returns mockk()
            }
        }
        every { SubscriptionUpdateParams.newBuilder() } answers {
            mockk {
                every { setOldPurchaseToken(any()) } answers {
                    launch = launch.copy(oldPurchaseToken = firstArg())
                    this@mockk
                }
                every { build() } answers {
                    require(!launch.oldPurchaseToken.isNullOrEmpty()) { "Old purchase token must be provided" }
                    mockk()
                }
            }
        }
        every { BillingFlowParams.newBuilder() } answers {
            mockk {
                every { setProductDetailsParamsList(any()) } returns this@mockk
                every { setSubscriptionUpdateParams(any()) } returns this@mockk
                every { setObfuscatedAccountId(any()) } answers {
                    launch = launch.copy(obfuscatedAccountId = firstArg())
                    this@mockk
                }
                every { build() } returns mockk()
            }
        }
    }

    // The real params do not tell their product type
    private fun mockPurchasesParams() {
        mockkStatic(QueryPurchasesParams::class)
        every { QueryPurchasesParams.newBuilder() } answers {
            var type = ""
            mockk {
                every { setProductType(any()) } answers {
                    type = firstArg()
                    this@mockk
                }
                every { build() } answers {
                    val params = mockk<QueryPurchasesParams>()
                    every { params.toString() } returns type
                    params
                }
            }
        }
    }

    data class Launch(
        val product: ProductDetails? = null,
        val offerToken: String? = null,
        val oldProductId: String? = null,
        val oldPurchaseToken: String? = null,
        val replacementMode: Int? = null,
        val obfuscatedAccountId: String? = null
    )

    companion object {
        const val TIMEOUT_MILLIS = 10_000L
    }
}