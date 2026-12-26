package com.urlaunched.android.purchase.data.billing

import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClient.BillingResponseCode
import com.android.billingclient.api.BillingClient.ConnectionState
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingResult
import com.urlaunched.android.common.response.Response
import com.urlaunched.android.purchase.data.mappers.toErrorData
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.withTimeoutOrNull

/**
 * The only billing client of the app and its connection to Google Play.
 *
 * All who call at the same time wait for one attempt to connect. The attempt runs in [scope], so a caller that is
 * cancelled does not stop it for the others.
 *
 * The automatic reconnection of the billing library is not used: with it opening the payment sheet can block the main
 * thread until there is a connection, and `BillingClient.isReady` is true without one.
 */
internal class BillingConnection(
    private val scope: CoroutineScope,
    private val timeoutMillis: Long,
    private val createClient: () -> BillingClient
) {
    private val lock = Any()
    private var client: BillingClient? = null
    private var attempt: Deferred<Attempt>? = null

    /** Connects when there is no connection yet. */
    suspend fun open(): Response<Unit> = call { billingResult(BillingResponseCode.OK) to Unit }

    /** Connects when needed and sends the [request], a second time when the connection is lost. */
    suspend fun <T : Any> call(request: suspend (BillingClient) -> Pair<BillingResult, T>): Response<T> {
        val (result, data) = callOnce(request)
            .takeUnless { (result, _) -> result.responseCode == BillingResponseCode.SERVICE_DISCONNECTED }
            ?: callOnce(request)

        return if (data != null && result.responseCode == BillingResponseCode.OK) {
            Response.Success(data)
        } else {
            Response.Error(result.toErrorData())
        }
    }

    private suspend fun <T : Any> callOnce(
        request: suspend (BillingClient) -> Pair<BillingResult, T>
    ): Pair<BillingResult, T?> {
        val attempt = connect()
        return if (attempt.client == null) attempt.result to null else request(attempt.client)
    }

    private suspend fun connect(): Attempt {
        val current = synchronized(lock) {
            val connected = client?.takeIf { it.connectionState == ConnectionState.CONNECTED }
            if (connected != null) return Attempt(billingResult(BillingResponseCode.OK), connected)

            attempt?.takeIf { it.isActive } ?: scope.async { startConnection() }.also { attempt = it }
        }
        return current.await()
    }

    private suspend fun startConnection(): Attempt {
        val client = synchronized(lock) { client ?: createClient().also { client = it } }
        val setupResult = CompletableDeferred<BillingResult>()

        client.startConnection(
            object : BillingClientStateListener {
                override fun onBillingSetupFinished(billingResult: BillingResult) {
                    setupResult.complete(billingResult)
                }

                // Changes nothing when the setup has finished before: the next call connects again
                override fun onBillingServiceDisconnected() {
                    setupResult.complete(billingResult(BillingResponseCode.SERVICE_DISCONNECTED))
                }
            }
        )

        val result = withTimeoutOrNull(timeoutMillis) { setupResult.await() }
        if (result == null) {
            // A client that is still connecting cannot be started again, and an ended one cannot be used again
            synchronized(lock) { this.client = null }
            client.endConnection()
            return Attempt(billingResult(BillingResponseCode.SERVICE_UNAVAILABLE, "no answer in $timeoutMillis ms"))
        }
        return Attempt(result, client.takeIf { result.responseCode == BillingResponseCode.OK })
    }

    private fun billingResult(responseCode: Int, message: String = "") =
        BillingResult.newBuilder().setResponseCode(responseCode).setDebugMessage(message).build()

    private class Attempt(val result: BillingResult, val client: BillingClient? = null)
}