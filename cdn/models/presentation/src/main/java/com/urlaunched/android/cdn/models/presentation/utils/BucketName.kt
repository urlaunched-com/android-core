package com.urlaunched.android.cdn.models.presentation.utils

private const val AWS_REGION = """(?:[a-z]{2}(?:-[a-z]+)+-\d+|external-1)"""
private const val R2_HOST = ".r2.cloudflarestorage.com"
private const val CONSOLE_HOST = "console.aws.amazon.com"
private const val CONSOLE_PATH = "s3/buckets/"

private val S3_HOST_WITHOUT_BUCKET = Regex("""s3(?:-fips)?(?:\.dualstack)?(?:[.-]$AWS_REGION)?\.amazonaws\.com.*""")
private val S3_HOST_WITH_BUCKET = Regex("""(.+)\.s3[.-].*amazonaws\.com.*""")
private val SHORT_S3_HOST_WITH_BUCKET = Regex("""([^.]+)\.amazonaws\.com.*""")

/**
 * Everything is in the bucket if [bucketLink] is empty. A link can have the bucket in its host or in its path, and the
 * configs of apps also have the address of the AWS console, so the names of the buckets are compared too.
 */
internal fun String.isInBucket(bucketLink: String): Boolean {
    val bucketName = getBucketName()

    return startsWith(bucketLink, ignoreCase = true) ||
        (!bucketName.isNullOrEmpty() && bucketName.equals(bucketLink.getBucketName(), ignoreCase = true))
}

private fun String.getBucketName(): String? {
    val address = substringAfter("://").trimStart('/').substringBefore('?')
    val host = address.substringBefore('/').substringBefore(':').lowercase()
    val path = address.substringAfter('/', "")

    return when {
        host.endsWith(CONSOLE_HOST) -> path.substringAfter(CONSOLE_PATH, "").substringBefore('/')
        host.endsWith(R2_HOST) -> getR2HostBucketName(host).ifEmpty { path.substringBefore('/') }
        S3_HOST_WITHOUT_BUCKET.matches(host) -> path.substringBefore('/')
        // The config can have only the name, another host says nothing about the bucket
        else -> (S3_HOST_WITH_BUCKET.matchEntire(host) ?: SHORT_S3_HOST_WITH_BUCKET.matchEntire(host))
            ?.groupValues
            ?.get(1)
            ?: takeIf { !contains('/') }
    }
}

// The host is "account" or "bucket.account", both can end with a jurisdiction
private fun getR2HostBucketName(host: String): String = host
    .removeSuffix(R2_HOST)
    .removeSuffix(".eu")
    .removeSuffix(".fedramp")
    .substringBefore('.', "")