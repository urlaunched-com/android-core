package com.urlaunched.android.cdn.models.presentation.utils

private const val R2_HOST = ".r2.cloudflarestorage.com"
private const val CONSOLE_HOST = ".console.aws."
private const val CONSOLE_PATH = "s3/buckets/"

// A link can have the bucket in its host or in its path, the address of the AWS console is used in the configs too
internal fun String.isSameBucket(link: String): Boolean {
    val bucketName = getBucketName()

    return bucketName.isNotEmpty() && bucketName.equals(link.getBucketName(), ignoreCase = true)
}

private fun String.getBucketName(): String {
    val address = substringAfter("://").trimStart('/').substringBefore('?')
    val host = address.substringBefore('/')
    val path = address.substringAfter('/', "")

    return when {
        host.contains(CONSOLE_HOST) -> path.substringAfter(CONSOLE_PATH, "").substringBefore('/')
        host.endsWith(R2_HOST) || host.startsWith("s3.") || host.startsWith("s3-") -> path.substringBefore('/')
        else -> host.substringBefore(".s3.").substringBefore(".s3-").substringBefore(".amazonaws.com")
    }
}