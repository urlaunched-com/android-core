package com.urlaunched.android.logger.aspect

import com.google.firebase.crashlytics.FirebaseCrashlytics
import com.urlaunched.android.common.response.ErrorData
import com.urlaunched.android.common.response.Response
import com.urlaunched.android.logger.aspect.samples.DefaultArgumentNotLoggableUseCase
import com.urlaunched.android.logger.aspect.samples.DefaultArgumentPagingUseCase
import com.urlaunched.android.logger.aspect.samples.DefaultArgumentUseCase
import com.urlaunched.android.logger.aspect.samples.EmptyFlowUseCase
import com.urlaunched.android.logger.aspect.samples.ErrorUseCase
import com.urlaunched.android.logger.aspect.samples.FlowUseCase
import com.urlaunched.android.logger.aspect.samples.ImmediateUseCase
import com.urlaunched.android.logger.aspect.samples.MultiStepUseCase
import com.urlaunched.android.logger.aspect.samples.NestedUseCase
import com.urlaunched.android.logger.aspect.samples.NotLoggableUseCase
import com.urlaunched.android.logger.aspect.samples.NotSuspendUseCase
import com.urlaunched.android.logger.aspect.samples.OtherThreadUseCase
import com.urlaunched.android.logger.aspect.samples.OverriddenFlowTypeUseCase
import com.urlaunched.android.logger.aspect.samples.OwnFlowTypeUseCase
import com.urlaunched.android.logger.aspect.samples.PagingUseCase
import com.urlaunched.android.logger.aspect.samples.RecursiveUseCase
import com.urlaunched.android.logger.aspect.samples.SampleRepository
import com.urlaunched.android.logger.aspect.samples.SampleViewModel
import com.urlaunched.android.logger.aspect.samples.StateFlowUseCase
import com.urlaunched.android.logger.aspect.samples.SuccessUseCase
import com.urlaunched.android.logger.aspect.samples.SuspendLambdaFlowUseCase
import com.urlaunched.android.logger.aspect.samples.SuspendLambdaUseCase
import com.urlaunched.android.logger.aspect.samples.ThrowingFlowUseCase
import com.urlaunched.android.logger.aspect.samples.ThrowingUseCase
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkAll
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.count
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger

// The aspect is woven into the sample classes by the java agent, see build.gradle and aop.xml
class KotlinAspectTest {
    private val logs = CopyOnWriteArrayList<String>()
    private val uncaughtExceptions = CopyOnWriteArrayList<Throwable>()
    private val starts = AtomicInteger()
    private val repository = SampleRepository()
    private val defaultExceptionHandler = Thread.getDefaultUncaughtExceptionHandler()

    @Before
    fun setUp() {
        val crashlytics = mockk<FirebaseCrashlytics>()
        every { crashlytics.log(any()) } answers { logs += firstArg<String>() }
        mockkStatic(FirebaseCrashlytics::class)
        every { FirebaseCrashlytics.getInstance() } returns crashlytics
        Thread.setDefaultUncaughtExceptionHandler { _, exception -> uncaughtExceptions += exception }
    }

    @After
    fun tearDown() {
        Thread.setDefaultUncaughtExceptionHandler(defaultExceptionHandler)
        unmockkAll()
    }

    @Test
    fun `view model method is logged without arguments`() {
        val result = SampleViewModel().updateLocation(latitude = 29.5, longitude = 47.5)

        assertEquals(77.0, result, 0.0)
        assertEquals(listOf("SampleViewModel.updateLocation()"), logs)
    }

    @Test
    fun `password and not loggable methods are not logged`() = runTest {
        SampleViewModel().onPasswordChange("password")
        SampleViewModel().notLoggable("value")
        NotLoggableUseCase(repository)("value")

        assertEquals(emptyList<String>(), logs)
    }

    @Test
    fun `success is logged without arguments and data`() = runTest {
        val response = SuccessUseCase(repository)("value")

        assertEquals(Response.Success("data-value"), response)
        assertEquals(listOf("SampleUseCases.invoke() Success"), logs)
    }

    @Test
    fun `error is logged with the code only`() = runTest {
        val response = ErrorUseCase(repository)("mail@example.com")

        assertEquals(Response.Error<String>(ErrorData(422, "mail@example.com is taken")), response)
        assertEquals(listOf("SampleUseCases.invoke() Error: 422"), logs)
    }

    @Test
    fun `use case that finishes without a suspension is logged once`() = runTest {
        val useCase = ImmediateUseCase(starts)

        assertEquals(Response.Success("value"), useCase("value"))
        assertEquals(Response.Success("slow"), useCase("slow"))
        assertEquals(Response.Error<String>(ErrorData(400, "empty")), useCase(""))
        assertEquals(3, starts.get())
        assertEquals(
            listOf(
                "SampleUseCases.invoke() Success",
                "SampleUseCases.invoke() Success",
                "SampleUseCases.invoke() Error: 400"
            ),
            logs
        )
    }

    @Test
    fun `not suspend use case returns its result and is not logged`() {
        assertEquals("data-value", NotSuspendUseCase()("value"))
        assertEquals(emptyList<String>(), logs)
    }

    @Test
    fun `exception of a suspend use case reaches the caller`() = runTest {
        val exception = runCatching { ThrowingUseCase()("message") }.exceptionOrNull()

        assertEquals("message", exception?.message)
        assertEquals(emptyList<String>(), logs)
    }

    @Test
    fun `multi-step use case runs once`() = runTest {
        val response = MultiStepUseCase(repository, starts)("value")

        assertEquals(Response.Success("data-data-value"), response)
        assertEquals(1, starts.get())
        assertEquals(listOf("SampleUseCases.invoke() Success"), logs)
    }

    @Test
    fun `nested use cases run once each`() = runTest {
        val response = NestedUseCase(MultiStepUseCase(repository, starts), starts)("value")

        assertEquals(Response.Success("data-data-value"), response)
        assertEquals(2, starts.get())
        assertEquals(List(2) { "SampleUseCases.invoke() Success" }, logs)
    }

    @Test
    fun `recursive use case runs once for every call`() = runTest {
        val response = RecursiveUseCase(starts)(3)

        assertEquals(Response.Success(3), response)
        assertEquals(4, starts.get())
    }

    @Test
    fun `parallel use cases do not affect each other`() = runTest {
        val useCase = NestedUseCase(MultiStepUseCase(repository, starts), starts)
        val responses = withContext(Dispatchers.Default) {
            List(PARALLEL_CALLS) { index -> async { useCase("$index") } }.awaitAll()
        }

        assertEquals(List(PARALLEL_CALLS) { index -> Response.Success("data-data-$index") }, responses)
        assertEquals(2 * PARALLEL_CALLS, starts.get())
    }

    @Test
    fun `flow is collected only by the caller`() = runTest {
        val flow = FlowUseCase(starts)("value")
        waitForBackgroundWork()
        assertEquals(0, starts.get())

        assertEquals(listOf("data-value"), flow.toList())
        assertEquals(1, starts.get())
        assertEquals(emptyList<String>(), logs)
    }

    @Test
    fun `paging data is logged once without arguments`() = runTest {
        val pagesCount = PagingUseCase(starts)("value").count()
        waitForBackgroundWork()

        assertEquals(2, pagesCount)
        assertEquals(1, starts.get())
        assertEquals(listOf("SampleUseCases.invoke()"), logs)
    }

    @Test
    fun `empty flow completes without exceptions`() = runTest {
        assertEquals(emptyList<String>(), EmptyFlowUseCase()().toList())
        waitForBackgroundWork()

        assertEquals(emptyList<Throwable>(), uncaughtExceptions)
    }

    @Test
    fun `exception of a flow reaches only the caller`() = runTest {
        val exception = runCatching { ThrowingFlowUseCase()("message").toList() }.exceptionOrNull()
        waitForBackgroundWork()

        assertEquals("message", exception?.message)
        assertEquals(emptyList<Throwable>(), uncaughtExceptions)
    }

    @Test
    fun `state flow keeps its type and value`() {
        assertEquals("state", StateFlowUseCase()().value)
    }

    @Test
    fun `caller stays on its dispatcher after a use case on another one`() = runTest {
        Executors.newSingleThreadExecutor().asCoroutineDispatcher().use { dispatcher ->
            withContext(dispatcher) {
                val callerThread = Thread.currentThread()
                val response = OtherThreadUseCase()()

                assertEquals(Response.Success("data"), response)
                assertEquals(callerThread, Thread.currentThread())
            }
        }
        assertEquals(listOf("SampleUseCases.invoke() Success"), logs)
    }

    @Test
    fun `suspend lambda is passed to a use case unchanged`() = runTest {
        val block: suspend () -> String = {
            delay(1)
            "data"
        }

        assertEquals(Response.Success("data"), SuspendLambdaUseCase()(block))
        assertEquals(listOf("data"), SuspendLambdaFlowUseCase()(block).toList())
    }

    @Test
    fun `use case with a default argument is logged once`() = runTest {
        assertEquals(Response.Success("data-default"), DefaultArgumentUseCase(repository)())
        assertEquals(1, DefaultArgumentPagingUseCase()().count())

        assertEquals(listOf("SampleUseCases.invoke() Success", "SampleUseCases.invoke()"), logs)
    }

    @Test
    fun `not loggable use case with a default argument is not logged`() = runTest {
        assertEquals(Response.Success("data-default"), DefaultArgumentNotLoggableUseCase(repository)())

        assertEquals(emptyList<String>(), logs)
    }

    @Test
    fun `flow of its own type keeps the type`() = runTest {
        assertEquals(listOf("data"), OwnFlowTypeUseCase()().toList())
        assertEquals(listOf("data"), OverriddenFlowTypeUseCase()().toList())
    }

    private fun runTest(block: suspend () -> Unit) = runBlocking { withTimeout(TIMEOUT) { block() } }

    // Time for a collection the aspect could have started on its own
    private suspend fun waitForBackgroundWork() = delay(BACKGROUND_WORK_TIMEOUT)

    private companion object {
        const val PARALLEL_CALLS = 1_000
        const val TIMEOUT = 30_000L
        const val BACKGROUND_WORK_TIMEOUT = 100L
    }
}