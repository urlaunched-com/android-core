package com.urlaunched.android.cdn.models.domain.cdn

data class CdnDomainModel(
    val id: Int,
    val cdnRawLink: String,
    val sizeKb: Int?,
    val mediaType: String?
) {
    // An R2 link has the bucket either in its path or in its host as S3
    private val isBucketInPath = R2_ACCOUNT_HOST.containsMatchIn(cdnRawLink)

    val bucket = when {
        isBucketInPath ->
            cdnRawLink
                .substringAfter("://")
                .substringAfter('/')
                .substringBefore('/')

        else -> {
            cdnRawLink
                .substringAfter("://")
                .substringBefore('.')
        }
    }

    val objectKey = when {
        isBucketInPath ->
            cdnRawLink
                .substringAfter("://")
                .substringAfter('/')
                .substringAfter('/')

        else -> {
            cdnRawLink
                .substringAfter("://")
                .substringAfter('/')
        }
    }

    companion object {
        private val R2_ACCOUNT_HOST = Regex(
            pattern = """^(?:https?://)?[^./]+(?:\.(?:eu|fedramp))?\.r2\.cloudflarestorage\.com(?::\d+)?/""",
            option = RegexOption.IGNORE_CASE
        )
    }
}