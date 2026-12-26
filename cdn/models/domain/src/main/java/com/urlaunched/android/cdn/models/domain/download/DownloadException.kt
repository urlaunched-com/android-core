package com.urlaunched.android.cdn.models.domain.download

import java.io.IOException

/** [code] is the HTTP code or one of the library's `ErrorCodes`. */
class DownloadException(val code: Int?, message: String?) : IOException(message)