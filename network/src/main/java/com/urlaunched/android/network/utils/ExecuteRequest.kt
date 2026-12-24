package com.urlaunched.android.network.utils

import com.urlaunched.android.common.response.ErrorCodes
import com.urlaunched.android.common.response.ErrorData
import com.urlaunched.android.common.socket.ActionCableSocketEventMessage
import com.urlaunched.android.common.socket.map
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.decodeFromJsonElement
import okhttp3.Call
import retrofit2.Invocation
import retrofit2.Response
import java.io.FileNotFoundException
import java.io.IOException
import java.lang.reflect.ParameterizedType
import java.lang.reflect.WildcardType
import com.urlaunched.android.common.response.Response as CommonResponse

@OptIn(ExperimentalSerializationApi::class)
val networkJson = Json {
    ignoreUnknownKeys = true
    coerceInputValues = true
    explicitNulls = false
}

inline fun <reified T : Any> executeSocketCallback(
    json: Json = networkJson,
    request: () -> Flow<ActionCableSocketEventMessage<JsonElement>>
): Flow<ActionCableSocketEventMessage<T>> = request().map { event ->
    event.map { messageJson ->
        messageJson?.let {
            json.decodeFromJsonElement<T>(messageJson)
        }
    }
}

suspend fun <T : Any> executeRequestAndGetAuthToken(
    request: suspend () -> Response<T>
): CommonResponse<Pair<T, AuthTokenWithResponseCode>> = try {
    request().executeRequestAndTryGetAuthToken()
} catch (e: Exception) {
    if (e is CancellationException) {
        throw e
    }

    createErrorFromException(e)
}

suspend fun <T : Any> executeRequest(request: suspend () -> Response<T>): CommonResponse<T> = try {
    val response = request.invoke()
    when (response.isSuccessful) {
        true -> CommonResponse.Success(response.requireBody())
        else -> createErrorResponse(response)
    }
} catch (e: Exception) {
    if (e is CancellationException) {
        throw e
    }

    createErrorFromException(e)
}

// TODO: Try to do better solution
suspend fun executeRequestNullable(request: suspend () -> Response<Unit>): CommonResponse<Unit> = try {
    val response = request.invoke()
    when (response.isSuccessful) {
        true -> CommonResponse.Success(Unit)
        else -> createErrorResponse(response)
    }
} catch (e: Exception) {
    if (e is CancellationException) {
        throw e
    }

    createErrorFromException(e)
}

suspend fun executeOkhttpRequest(request: suspend () -> Call): CommonResponse<Unit> = try {
    request.invoke().executeCancellable { response ->
        if (response.isSuccessful) {
            CommonResponse.Success(Unit)
        } else {
            CommonResponse.Error(createHttpErrorData(code = response.code, message = response.message))
        }
    }
} catch (e: Exception) {
    if (e is CancellationException) {
        throw e
    }

    createErrorFromException(e)
}

@Suppress("UNCHECKED_CAST")
private fun <T : Any> Response<T>.requireBody(): T {
    val body = body()

    return when {
        body != null -> body
        isUnitExpected() -> Unit as T
        else -> throw EmptyBodyException(code())
    }
}

// Retrofit has no body for the codes 204 and 205 even if the API method returns Unit, so its type is checked here:
// the last parameter of a suspend method is Continuation<? super Response<T>>
private fun Response<*>.isUnitExpected(): Boolean {
    val method = raw().request.tag(Invocation::class.java)?.method()
    val continuationType = method?.genericParameterTypes?.lastOrNull() as? ParameterizedType
    val responseType = (continuationType?.actualTypeArguments?.firstOrNull() as? WildcardType)?.lowerBounds?.firstOrNull()

    return (responseType as? ParameterizedType)?.actualTypeArguments?.firstOrNull() == Unit::class.java
}

private class EmptyBodyException(code: Int) :
    IllegalArgumentException("The response with the code $code has no body")

private fun mapJsonToErrorString(json: JsonObject): String {
    val meta = "meta"
    val separator = ": "

    return json.entries
        .filter { it.key != meta }
        .mapNotNull { entry ->
            when (entry.value) {
                is JsonPrimitive -> {
                    if ((entry.value as JsonPrimitive).isString) {
                        entry.key + separator + entry.value.toErrorText()
                    } else {
                        null
                    }
                }

                is JsonArray -> {
                    (entry.value as JsonArray)
                        .takeIf { it.isNotEmpty() }
                        ?.joinToString("\n") { value -> entry.key + separator + value.toErrorText() }
                }

                is JsonObject -> {
                    mapJsonToErrorString((entry.value as JsonObject))
                }
            }
        }
        .joinToString("\n")
}

private fun JsonElement.toErrorText(): String = if (this is JsonPrimitive) content else toString().replace("\"", "")

private fun <T : Any> createErrorResponse(response: Response<T>): CommonResponse.Error<T> {
    val validationErrors = if (response.code() == ErrorCodes.INVALID_PARAMS) {
        response.errorBody()?.string()?.let(::parseJsonObject)
    } else {
        null
    }
    val errorData = if (validationErrors != null) {
        val errors = mapJsonToErrorString(validationErrors)

        val errorEntry = "errors"
        val errorKeys = (validationErrors[errorEntry] as? JsonObject)?.keys

        ErrorData(
            code = response.code(),
            message = errors.takeIf { it.isNotBlank() } ?: response.code().toString(),
            errorKeys = errorKeys?.toList() ?: emptyList()
        )
    } else {
        createHttpErrorData(code = response.code(), message = response.message())
    }

    return CommonResponse.Error(
        errorData
    )
}

private fun parseJsonObject(text: String): JsonObject? = try {
    networkJson.parseToJsonElement(text) as? JsonObject
} catch (e: SerializationException) {
    null
}

private fun createHttpErrorData(code: Int, message: String) = ErrorData(
    code = code,
    message = message.takeIf { it.isNotBlank() } ?: code.toString()
)

private fun <T : Any> createErrorFromException(e: Exception): CommonResponse.Error<T> {
    val isConnectionError = e.isConnectionError()
    if (!isConnectionError) {
        reportToCrashlytics(e)
    }

    return CommonResponse.Error(
        ErrorData(
            code = when {
                isConnectionError -> ErrorCodes.INTERNET_CONNECTION_ERROR
                e is IllegalArgumentException -> ErrorCodes.JSON_VALIDATION_ERROR
                else -> ErrorCodes.UNKNOWN_ERROR
            },
            // The original message has a part of the response
            message = if (e is SerializationException) {
                listOfNotNull("Unexpected response", e.jsonPath).joinToString(" at ")
            } else {
                e.message
            }
        )
    )
}

// A file that can't be read for an upload is the only IOException here that has nothing to do with the connection
private fun Exception.isConnectionError() = this is IOException && this !is FileNotFoundException