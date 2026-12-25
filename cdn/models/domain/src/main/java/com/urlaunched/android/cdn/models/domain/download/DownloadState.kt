package com.urlaunched.android.cdn.models.domain.download

import java.io.File

/** All sizes are in KB, 1 KB is 1024 bytes. */
sealed class DownloadState {
    /** @param total the size of the whole file, at least 1; null until the server has told it or if it does not. */
    data class Downloading(val progress: Long, val total: Long? = null) : DownloadState()
    data class Finished(val progress: Long, val file: File) : DownloadState()
    data class Failed(val error: Throwable? = null) : DownloadState()
}