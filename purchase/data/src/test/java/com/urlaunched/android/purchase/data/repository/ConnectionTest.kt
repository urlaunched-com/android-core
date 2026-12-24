package com.urlaunched.android.purchase.data.repository

import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClient.BillingResponseCode
import com.urlaunched.android.common.response.Response
import com.urlaunched.android.purchase.data.FakeGooglePlay
import com.urlaunched.android.purchase.data.requireData
import com.urlaunched.android.purchase.data.subscription
import com.urlaunched.android.purchase.data.typedError
import com.urlaunched.android.purchase.domain.errors.PurchaseError
import com.urlaunched.android.purchase.models.domain.PurchaseTypeDomainModel.SUBSCRIPTION
import io.mockk.every
import io.mockk.unmockkAll
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ConnectionTest {
    private val googlePlay = FakeGooglePlay()

    @After
    fun tearDown() = unmockkAll()

    @Test
    fun `the client gets the application context and not the activity`() = runTest {
        googlePlay.repository(this).billingSetup()

        assertEquals(listOf(googlePlay.applicationContext), googlePlay.clientContexts)
    }

    @Test
    fun `parallel callers share one client and one connection`() = runTest {
        googlePlay.setupCode = null
        val repository = googlePlay.repository(this)

        val setup = async { repository.billingSetup() }
        val secondSetup = async { repository.billingSetup() }
        val purchases = async { repository.getUserPurchases(SUBSCRIPTION) }
        runCurrent()
        assertFalse(setup.isCompleted || secondSetup.isCompleted || purchases.isCompleted)
        googlePlay.finishSetup()

        assertEquals(Response.Success(Unit), setup.await())
        assertEquals(Response.Success(Unit), secondSetup.await())
        assertEquals(Response.Success(emptyList<Any>()), purchases.await())
        assertEquals(1, googlePlay.clients.size)
        assertEquals(1, googlePlay.connectionsStarted)
    }

    @Test
    fun `a cancelled caller does not stop the connection for the others`() = runTest {
        googlePlay.setupCode = null
        val repository = googlePlay.repository(this)

        val cancelled = async { repository.billingSetup() }
        val other = async { repository.billingSetup() }
        runCurrent()
        cancelled.cancel()
        runCurrent()
        googlePlay.finishSetup()

        assertEquals(Response.Success(Unit), other.await())
        assertEquals(1, googlePlay.connectionsStarted)
    }

    @Test
    fun `an open connection is used again`() = runTest {
        val repository = googlePlay.repository(this)

        repository.billingSetup()
        repository.billingSetup()
        repository.getUserPurchases(SUBSCRIPTION)

        assertEquals(1, googlePlay.connectionsStarted)
    }

    @Test
    fun `the next call after a drop connects the same client again`() = runTest {
        val repository = googlePlay.repository(this)
        repository.billingSetup()
        googlePlay.dropConnection()

        assertEquals(Response.Success(emptyList<Any>()), repository.getUserPurchases(SUBSCRIPTION))
        assertEquals(1, googlePlay.clients.size)
        assertEquals(2, googlePlay.connectionsStarted)
    }

    @Test
    fun `a drop during the setup starts one more attempt`() = runTest {
        googlePlay.setupCode = null
        val repository = googlePlay.repository(this)

        val setup = async { repository.billingSetup() }
        runCurrent()
        googlePlay.dropConnection()
        runCurrent()
        googlePlay.finishSetup()

        assertEquals(Response.Success(Unit), setup.await())
        assertEquals(2, googlePlay.connectionsStarted)
    }

    @Test
    fun `two drops during the setup are an error`() = runTest {
        googlePlay.setupCode = null
        val repository = googlePlay.repository(this)

        val setup = async { repository.billingSetup() }
        runCurrent()
        googlePlay.dropConnection()
        runCurrent()
        googlePlay.dropConnection()

        assertEquals(PurchaseError.SERVICE_UNAVAILABLE, setup.await().typedError)
        assertEquals(2, googlePlay.connectionsStarted)
    }

    @Test
    fun `a request that meets a drop is sent again`() = runTest {
        googlePlay.products = listOf(subscription())
        googlePlay.productsCodes += BillingResponseCode.SERVICE_DISCONNECTED

        val products = googlePlay.repository(this).getProductsInfo(listOf("any"), SUBSCRIPTION)

        assertEquals(1, products.requireData().size)
        assertEquals(2, googlePlay.connectionsStarted)
        assertEquals(2, googlePlay.productRequests)
    }

    @Test
    fun `a request that meets two drops is an error`() = runTest {
        googlePlay.productsCodes += List(2) { BillingResponseCode.SERVICE_DISCONNECTED }

        val products = googlePlay.repository(this).getProductsInfo(listOf("any"), SUBSCRIPTION)

        assertEquals(PurchaseError.SERVICE_UNAVAILABLE, products.typedError)
        assertEquals(2, googlePlay.productRequests)
    }

    @Test
    fun `a connection without an answer ends after the time limit`() = runTest {
        googlePlay.setupCode = null
        val repository = googlePlay.repository(this)

        val setup = async { repository.billingSetup() }
        advanceTimeBy(FakeGooglePlay.TIMEOUT_MILLIS)
        assertFalse(setup.isCompleted)
        advanceTimeBy(1)
        runCurrent()

        assertTrue(setup.isCompleted)
        assertEquals(PurchaseError.SERVICE_UNAVAILABLE, setup.await().typedError)
        assertEquals(googlePlay.clients, googlePlay.endedClients)
    }

    @Test
    fun `the call after the time limit connects a new client`() = runTest {
        googlePlay.setupCode = null
        val repository = googlePlay.repository(this)
        repository.billingSetup()
        googlePlay.setupCode = BillingResponseCode.OK

        assertEquals(Response.Success(Unit), repository.billingSetup())
        assertEquals(2, googlePlay.clients.size)
        assertEquals(listOf(googlePlay.clients.first()), googlePlay.endedClients)
    }

    @Test
    fun `a failed setup is returned and the next call tries again`() = runTest {
        googlePlay.setupCode = BillingResponseCode.BILLING_UNAVAILABLE
        val repository = googlePlay.repository(this)

        assertEquals(PurchaseError.BILLING_UNAVAILABLE, repository.getUserPurchases(SUBSCRIPTION).typedError)
        googlePlay.setupCode = BillingResponseCode.OK
        assertEquals(Response.Success(emptyList<Any>()), repository.getUserPurchases(SUBSCRIPTION))
        assertEquals(1, googlePlay.clients.size)
    }

    @Test
    fun `an exception of the billing library is an error and not a crash`() = runTest {
        every { BillingClient.newBuilder(any()) } throws IllegalStateException("broken")

        assertEquals(PurchaseError.UNKNOWN, googlePlay.repository(this).billingSetup().typedError)
    }
}