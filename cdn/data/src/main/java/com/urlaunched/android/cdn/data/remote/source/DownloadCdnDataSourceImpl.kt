package com.urlaunched.android.cdn.data.remote.source

import com.urlaunched.android.cdn.data.remote.api.CdnMediaApi
import com.urlaunched.android.cdn.models.domain.download.DownloadException
import com.urlaunched.android.cdn.models.domain.download.DownloadState
import com.urlaunched.android.cdn.models.domain.download.DownloadableCdnDomainModel
import com.urlaunched.android.common.response.Response
import com.urlaunched.android.common.response.map
import com.urlaunched.android.network.utils.executeCancellable
import com.urlaunched.android.network.utils.executeRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.flowOf
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.ResponseBody
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection

private const val BYTES_IN_KB = 1024

class DownloadCdnDataSourceImpl(
    private val cdnMediaApi: CdnMediaApi,
    private val okHttpClient: OkHttpClient
) : DownloadCdnDataSource {
    override suspend fun downloadFile(downloadableCdn: DownloadableCdnDomainModel, path: String): Flow<DownloadState> =
        when (downloadableCdn) {
            is DownloadableCdnDomainModel.Public -> {
                downloadFileWithStreaming(downloadableCdn.link, path)
            }

            is DownloadableCdnDomainModel.Private -> {
                when (
                    val response = executeRequest { cdnMediaApi.generateDownloadLink(downloadableCdn.id) }
                ) {
                    is Response.Success -> {
                        downloadFileWithStreaming(response.data.downloadLink, path)
                    }

                    is Response.Error -> {
                        flowOf(
                            DownloadState.Failed(
                                DownloadException(code = response.error.code, message = response.error.message)
                            )
                        )
                    }
                }
            }
        }

    override suspend fun getPrivateFileLink(downloadableCdn: DownloadableCdnDomainModel.Private): Response<String> =
        executeRequest {
            cdnMediaApi.generateDownloadLink(downloadableCdn.id)
        }.map {
            it.downloadLink
        }

    private fun downloadFileWithStreaming(link: String, path: String): Flow<DownloadState> = channelFlow {
        try {
            val request = Request.Builder()
                .url(link)
                .build()

            send(DownloadState.Downloading(0))

            val finishedState = okHttpClient.newCall(request).executeCancellable { response ->
                val destinationFile = File(path + request.url.getFileExtension())
                val body = response.requireBody()
                val total = body.contentLength().takeIf { it > 0 }?.let { (it + BYTES_IN_KB - 1) / BYTES_IN_KB }
                val progress = body.writeTo(destinationFile) { progress ->
                    // A slow collector misses a part of the progress instead of blocking the thread of the download
                    trySend(DownloadState.Downloading(progress, total))
                }

                DownloadState.Finished(progress = progress, file = destinationFile)
            }

            send(finishedState)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            send(DownloadState.Failed(e))
        }
    }

    // The link of a private file is signed, so it can't be a part of the message
    private fun okhttp3.Response.requireBody(): ResponseBody {
        if (!isSuccessful) {
            throw DownloadException(code = code, message = message.ifBlank { code.toString() })
        }

        return body.takeIf { code != HttpURLConnection.HTTP_NO_CONTENT }
            ?: throw DownloadException(code = code, message = "The response has no content")
    }

    /** @return the size of the file in KB. */
    private fun ResponseBody.writeTo(file: File, onProgress: (progress: Long) -> Unit): Long {
        val outputStream = file.outputStream()
        var progressBytes = 0L

        try {
            outputStream.use {
                byteStream().use { inputStream ->
                    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                    var bytes = inputStream.read(buffer)

                    while (bytes >= 0) {
                        outputStream.write(buffer, 0, bytes)
                        progressBytes += bytes
                        bytes = inputStream.read(buffer)

                        onProgress(progressBytes / BYTES_IN_KB)
                    }
                }
            }
        } catch (e: IOException) {
            file.delete()
            throw e
        }

        return progressBytes / BYTES_IN_KB
    }

    private fun HttpUrl.getFileExtension(): String {
        val extension = encodedPathSegments.last().substringAfterLast('.', "")

        return if (extension.isEmpty()) "" else ".$extension"
    }
}