package com.urlaunched.android.logger.aspect.samples

import androidx.paging.PagingData
import com.urlaunched.android.common.response.ErrorData
import com.urlaunched.android.common.response.Response
import com.urlaunched.android.logger.annotations.NotLoggable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flow
import java.util.concurrent.atomic.AtomicInteger

class SampleRepository {
    suspend fun getData(value: String): Response<String> {
        delay(1)
        return Response.Success("data-$value")
    }

    suspend fun getError(value: String): Response<String> {
        delay(1)
        return Response.Error(ErrorData(code = 422, message = "$value is taken"))
    }
}

class SuccessUseCase(private val repository: SampleRepository) {
    suspend operator fun invoke(value: String) = repository.getData(value)
}

class ErrorUseCase(private val repository: SampleRepository) {
    suspend operator fun invoke(value: String) = repository.getError(value)
}

class NotLoggableUseCase(private val repository: SampleRepository) {
    @NotLoggable
    suspend operator fun invoke(value: String) = repository.getData(value)
}

class NotSuspendUseCase {
    operator fun invoke(value: String) = "data-$value"
}

class ThrowingUseCase {
    suspend operator fun invoke(message: String): Response<String> {
        delay(1)
        error(message)
    }
}

class MultiStepUseCase(private val repository: SampleRepository, private val starts: AtomicInteger) {
    suspend operator fun invoke(value: String): Response<String> {
        starts.incrementAndGet()
        val first = repository.getData(value) as Response.Success
        val second = repository.getData(first.data) as Response.Success

        return Response.Success(second.data)
    }
}

class NestedUseCase(private val multiStepUseCase: MultiStepUseCase, private val starts: AtomicInteger) {
    suspend operator fun invoke(value: String): Response<String> {
        starts.incrementAndGet()
        delay(1)
        val response = multiStepUseCase(value)
        delay(1)

        return response
    }
}

class RecursiveUseCase(private val starts: AtomicInteger) {
    suspend operator fun invoke(depth: Int): Response<Int> {
        starts.incrementAndGet()
        delay(1)

        return if (depth == 0) Response.Success(0) else retry(depth)
    }

    private suspend fun retry(depth: Int): Response<Int> {
        delay(1)
        val response = invoke(depth - 1) as Response.Success
        delay(1)

        return Response.Success(response.data + 1)
    }
}

class FlowUseCase(private val starts: AtomicInteger) {
    operator fun invoke(value: String): Flow<String> = flow {
        starts.incrementAndGet()
        emit("data-$value")
    }
}

class PagingUseCase(private val starts: AtomicInteger) {
    operator fun invoke(value: String): Flow<PagingData<String>> = flow {
        starts.incrementAndGet()
        emit(PagingData.from(listOf(value)))
        emit(PagingData.empty())
    }
}

class EmptyFlowUseCase {
    operator fun invoke(): Flow<String> = emptyFlow()
}

class ThrowingFlowUseCase {
    operator fun invoke(message: String): Flow<String> = flow { error(message) }
}

class StateFlowUseCase {
    private val state = MutableStateFlow("state")

    operator fun invoke(): StateFlow<String> = state
}