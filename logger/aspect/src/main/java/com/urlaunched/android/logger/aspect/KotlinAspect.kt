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
import kotlin.coroutines.jvm.internal.CoroutineStackFrame

@Aspect
class KotlinAspect {
    @Before(
        "execution(public * *..*ViewModel.*(..)) && " + "!execution(* *..*ViewModel.access$*(..)) && " + "!execution(* *..*ViewModel.getUiState(..)) && " + "!execution(* *..*ViewModel.getSideEffect(..)) && " + "!execution(* *..*ViewModel.*showSnackbar*(..)) && " + "!execution(* *..*ViewModel.*showSnackBar*(..)) && " + "!execution(* *..*ViewModel.*onPassword*(..)) && !@annotation(com.urlaunched.android.logger.annotations.NotLoggable)"
    )
    fun log(joinPoint: JoinPoint?) {
        Firebase.crashlytics.log(joinPoint.toLogMessage())
    }

    @Around("execution(public * *..*UseCase.*(..)) && !execution(* *..*UseCase.access$*(..)) && !@annotation(com.urlaunched.android.logger.annotations.NotLoggable)")
    fun invokeUseCase(joinPoint: ProceedingJoinPoint?): Any? {
        val args = joinPoint?.args
        val continuationIndex = args?.indexOfFirst { it is Continuation<*> } ?: -1

        return if (args != null && continuationIndex >= 0) {
            invokeSuspendUseCase(joinPoint, args, continuationIndex)
        } else {
            invokeRegularUseCase(joinPoint)
        }
    }

    private fun invokeSuspendUseCase(joinPoint: ProceedingJoinPoint, args: Array<Any?>, continuationIndex: Int): Any? {
        val continuation = args[continuationIndex] as Continuation<Any?>

        if (!continuation.isResumedBy(joinPoint)) {
            args[continuationIndex] = LoggingContinuation(
                continuation = continuation,
                joinPoint = joinPoint.staticPart,
                message = joinPoint.toLogMessage()
            )
        }

        return joinPoint.proceed(args)
    }

    // After every suspension the compiled use case calls itself with its own continuation.
    // Wrapping that one again would start the use case from the beginning.
    // Frames of the same class are skipped, because a recursive use case has one for each call
    private fun Continuation<*>.isResumedBy(joinPoint: JoinPoint): Boolean {
        val callerFrame = generateSequence(this as? CoroutineStackFrame) { it.callerFrame }
            .firstOrNull { it.javaClass != javaClass }

        return callerFrame is LoggingContinuation && callerFrame.joinPoint === joinPoint.staticPart
    }

    private fun invokeRegularUseCase(joinPoint: ProceedingJoinPoint?): Any? = when (val result = joinPoint?.proceed()) {
        // The caller expects a SharedFlow or a StateFlow back, so it can't be wrapped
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
            when (val response = result.getOrNull()) {
                is Response.Success<*> -> {
                    Firebase.crashlytics.log("$message $SUCCESS_RESULT")
                }

                is Response.Error<*> -> {
                    Firebase.crashlytics.log("$message ${ERROR.format(response.error.code)}")
                }
            }

            continuation.resumeWith(result)
        }
    }
}

@Deprecated("Results are not logged anymore")
const val SUCCESS = "Success: %s"
const val ERROR = "Error: %s"
private const val SUCCESS_RESULT = "Success"