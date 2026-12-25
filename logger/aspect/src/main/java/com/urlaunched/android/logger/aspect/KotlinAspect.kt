package com.urlaunched.android.logger.aspect

import androidx.paging.PagingData
import com.google.firebase.Firebase
import com.google.firebase.crashlytics.crashlytics
import com.urlaunched.android.common.pagination.PagingFlowWithMeta
import com.urlaunched.android.common.response.Response
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.flow
import org.aspectj.lang.JoinPoint
import org.aspectj.lang.ProceedingJoinPoint
import org.aspectj.lang.annotation.Around
import org.aspectj.lang.annotation.Aspect
import org.aspectj.lang.annotation.Before
import kotlin.coroutines.Continuation
import kotlin.coroutines.intrinsics.COROUTINE_SUSPENDED
import kotlin.coroutines.intrinsics.intercepted
import kotlin.coroutines.jvm.internal.CoroutineStackFrame

@Aspect
class KotlinAspect {
    @Before(
        "execution(public * *..*ViewModel.*(..)) && " + "!execution(* *..*ViewModel.access$*(..)) && " + "!execution(* *..*ViewModel.getUiState(..)) && " + "!execution(* *..*ViewModel.getSideEffect(..)) && " + "!execution(* *..*ViewModel.*showSnackbar*(..)) && " + "!execution(* *..*ViewModel.*showSnackBar*(..)) && " + "!execution(* *..*ViewModel.*onPassword*(..)) && !@annotation(com.urlaunched.android.logger.annotations.NotLoggable)"
    )
    fun log(joinPoint: JoinPoint?) {
        Firebase.crashlytics.log(joinPoint.toLogMessage())
    }

    // The bodies of the @Around methods are copied into the use cases, so the code that needs private classes is in separate methods.
    // A suspend function is recognized by its signature, because a suspend lambda in the arguments is a Continuation too
    @Around("execution(public java.lang.Object *..*UseCase.*(.., kotlin.coroutines.Continuation)) && !execution(* *..*UseCase.access$*(..)) && !@annotation(com.urlaunched.android.logger.annotations.NotLoggable)")
    fun invokeSuspendUseCase(joinPoint: ProceedingJoinPoint): Any? = proceedSuspendUseCase(joinPoint)

    // Only the exact return types, because the result is replaced with another Flow. An override with its own type
    // matches the type of the overridden method too, so it is excluded separately.
    // $default is generated for default arguments, it calls the use case itself and doesn't have its annotations
    @Around("(execution(public kotlinx.coroutines.flow.Flow *..*UseCase.*(..)) || execution(public com.urlaunched.android.common.pagination.PagingFlowWithMeta *..*UseCase.*(..))) && !execution((kotlinx.coroutines.flow.Flow+ && !kotlinx.coroutines.flow.Flow) *..*UseCase.*(..)) && !execution(* *..*UseCase.*\$default(..)) && !execution(* *..*UseCase.access$*(..)) && !@annotation(com.urlaunched.android.logger.annotations.NotLoggable)")
    fun invokeUseCase(joinPoint: ProceedingJoinPoint?): Any? = proceedFlowUseCase(joinPoint)

    private fun proceedSuspendUseCase(joinPoint: ProceedingJoinPoint): Any? {
        val args = joinPoint.args
        val continuation = args.last() as Continuation<Any?>

        if (continuation.isResumedBy(joinPoint)) return joinPoint.proceed(args)

        val message = joinPoint.toLogMessage()
        args[args.lastIndex] = LoggingContinuation(
            continuation = continuation,
            joinPoint = joinPoint.staticPart,
            message = message
        )

        // A use case that finishes without a suspension returns its result and does not resume the continuation
        return joinPoint.proceed(args).also { result ->
            if (result !== COROUTINE_SUSPENDED) logResponse(message, result)
        }
    }

    // After every suspension the compiled use case calls itself with its own continuation.
    // Wrapping that one again would start the use case from the beginning.
    // Frames of the same class are skipped, because a recursive use case has one for each call
    private fun Continuation<*>.isResumedBy(joinPoint: JoinPoint): Boolean {
        val callerFrame = generateSequence(this as? CoroutineStackFrame) { it.callerFrame }
            .firstOrNull { it.javaClass != javaClass }

        return callerFrame is LoggingContinuation && callerFrame.joinPoint === joinPoint.staticPart
    }

    private fun proceedFlowUseCase(joinPoint: ProceedingJoinPoint?): Any? = when (val result = joinPoint?.proceed()) {
        // It never completes and can be read as a state, so it isn't wrapped
        is SharedFlow<*> -> {
            result
        }

        is Flow<*> -> {
            result.logFirstPagingData(joinPoint.toLogMessage())
        }

        is PagingFlowWithMeta<*, *> -> {
            Firebase.crashlytics.log(joinPoint.toLogMessage())
            result
        }

        else -> {
            result
        }
    }

    // Arguments and results can hold personal data, so only the class and the method name are logged.
    // The class name comes from the source file, because R8 can rename the class itself
    private fun JoinPoint?.toLogMessage(): String {
        val className = this?.sourceLocation?.fileName?.substringBeforeLast(".")
        val methodName = this?.signature?.name

        return "$className.$methodName()"
    }

    private fun <T> Flow<T>.logFirstPagingData(message: String): Flow<T> = flow {
        var isLogged = false

        collect { data ->
            if (!isLogged && data is PagingData<*>) {
                isLogged = true
                Firebase.crashlytics.log(message)
            }

            emit(data)
        }
    }

    private class LoggingContinuation(
        private val continuation: Continuation<Any?>,
        val joinPoint: JoinPoint.StaticPart,
        private val message: String
    ) : Continuation<Any?>, CoroutineStackFrame {
        override val context = continuation.context
        override val callerFrame = continuation as? CoroutineStackFrame

        override fun getStackTraceElement(): StackTraceElement? = null

        override fun resumeWith(result: Result<Any?>) {
            logResponse(message, result.getOrNull())

            // The use case can finish on any thread, the caller has to continue on its own dispatcher
            continuation.intercepted().resumeWith(result)
        }
    }
}

@Deprecated("Results are not logged anymore")
const val SUCCESS = "Success: %s"
const val ERROR = "Error: %s"
private const val SUCCESS_RESULT = "Success"

private fun logResponse(message: String, response: Any?) {
    when (response) {
        is Response.Success<*> -> {
            Firebase.crashlytics.log("$message $SUCCESS_RESULT")
        }

        is Response.Error<*> -> {
            Firebase.crashlytics.log("$message ${ERROR.format(response.error.code)}")
        }
    }
}