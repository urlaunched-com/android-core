package com.urlaunched.android.cdn.models.remote.cdn

import com.urlaunched.android.cdn.models.domain.cdn.CdnDomainModel
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class CdnRemoteModel(
    @SerialName("id")
    val id: Int,
    @SerialName("media_type")
    val mediaType: String?,
    @SerialName("media_url")
    val mediaUrl: String,
    @SerialName("size_kb")
    val sizeKb: Int?
)

fun CdnRemoteModel.toDomainModel() = CdnDomainModel(
    id = id,
    cdnRawLink = mediaUrl,
    sizeKb = sizeKb,
    mediaType = mediaType
)

fun CdnDomainModel.toRemoteModel() = CdnRemoteModel(
    id = id,
    mediaType = mediaType,
    mediaUrl = cdnRawLink,
    sizeKb = sizeKb
)