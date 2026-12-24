package com.urlaunched.android.common.pagination

import com.urlaunched.android.common.response.ErrorData

/** The error of a page that was not loaded, with everything the server told about it. */
class PagingException(val error: ErrorData) : Exception(error.message.orEmpty())