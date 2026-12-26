package com.urlaunched.android.ble.utils

import com.urlaunched.android.common.response.ErrorData
import com.urlaunched.android.common.response.Response
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

internal suspend fun <T : Any> Result<T>.toResponse() = fold(
    onSuccess = { data ->
        Response.Success(data)
    },
    onFailure = { cause ->
        // Only the cancellation of the caller is thrown on. Kable throws one too when it closes the device, that is an
        // error for the caller
        currentCoroutineContext().ensureActive()
        Response.Error(ErrorData(code = null, message = cause.message))
    }
)