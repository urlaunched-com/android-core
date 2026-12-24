package com.urlaunched.android.cdn.models.presentation.cdn

import com.urlaunched.android.cdn.models.domain.cdn.CdnDomainModel
import com.urlaunched.android.cdn.models.presentation.CdnConfig
import org.junit.Assert.assertEquals
import org.junit.Test

class CdnPresentationModelTest {
    @Test
    fun `object of the private bucket never gets a public link`() {
        getRawLinks("app-private").forEach { rawLink ->
            getBucketLinks("app-private").forEach { privateBucket -> checkIsPrivate(rawLink, privateBucket) }
        }
    }

    @Test
    fun `private bucket in the path of an S3 link is recognized`() {
        listOf(
            "https://s3.eu-central-1.amazonaws.com/app-private/1/file.pdf",
            "https://s3-eu-central-1.amazonaws.com/app-private/1/file.pdf",
            "https://s3.amazonaws.com/app-private/1/file.pdf"
        ).forEach { rawLink ->
            getBucketLinks("app-private").forEach { privateBucket -> checkIsPrivate(rawLink, privateBucket) }
        }
    }

    @Test
    fun `object of another bucket gets a public link`() {
        (getRawLinks("app-general") + getRawLinks("app-private-previews")).forEach { rawLink ->
            getBucketLinks("app-private")
                // This link is the beginning of the links of the other bucket too, such an object stays private
                .filterNot { rawLink.startsWith(it, ignoreCase = true) }
                .forEach { privateBucket -> checkIsPublic(rawLink, privateBucket) }
        }
    }

    @Test
    fun `name of a bucket can look like an S3 host`() {
        val rawLinks = listOf(
            "https://s3-private.s3.eu-central-1.amazonaws.com/1/file.pdf",
            "https://s3-private.s3.amazonaws.com/1/file.pdf"
        )

        rawLinks.forEach { rawLink ->
            getBucketLinks("s3-private").forEach { privateBucket -> checkIsPrivate(rawLink, privateBucket) }
            getBucketLinks("s3-general").forEach { privateBucket -> checkIsPublic(rawLink, privateBucket) }
        }
    }

    @Test
    fun `other hosts are compared by the beginning of the link`() {
        listOf("https://storage.googleapis.com", "https://media.example.com", "http://localhost:9000").forEach { host ->
            checkIsPrivate(rawLink = "$host/private/1/file.pdf", privateBucket = "$host/private")
            checkIsPrivate(rawLink = "${host.uppercase()}/private/1/file.pdf", privateBucket = "$host/private")
            checkIsPublic(
                rawLink = "$host/public/1/file.pdf",
                privateBucket = "$host/private",
                link = "https://media.example.com/public/1/file.pdf"
            )
        }
    }

    @Test
    fun `everything is private when the private bucket is not set`() {
        val model = createModel("https://app-general.s3.amazonaws.com/1/file.pdf").toCdnPresentationModel(createConfig(""))

        assertEquals("https://api.example.com/signed_downloads/5", model.link)
    }

    private fun getRawLinks(bucket: String) = listOf(
        "https://$bucket.s3.eu-central-1.amazonaws.com/1/file.pdf",
        "https://$bucket.s3.amazonaws.com/1/file.pdf",
        "https://$bucket.s3-eu-central-1.amazonaws.com/1/file.pdf",
        "https://$bucket.S3.EU-CENTRAL-1.AMAZONAWS.COM/1/file.pdf",
        "https://$bucket.s3.amazonaws.com:443/1/file.pdf",
        "https://account.r2.cloudflarestorage.com/$bucket/1/file.pdf",
        "https://account.eu.r2.cloudflarestorage.com/$bucket/1/file.pdf",
        "https://ACCOUNT.R2.CLOUDFLARESTORAGE.COM/$bucket/1/file.pdf",
        "https://$bucket.account.r2.cloudflarestorage.com/1/file.pdf",
        "https://$bucket.account.eu.r2.cloudflarestorage.com/1/file.pdf"
    )

    private fun getBucketLinks(bucket: String) = listOf(
        "https://$bucket.s3.eu-central-1.amazonaws.com",
        "https://$bucket.s3.eu-central-1.amazonaws.com/",
        "https://$bucket.s3.amazonaws.com",
        "https://$bucket.S3.AMAZONAWS.COM",
        "https://$bucket.amazonaws.com",
        "https:///$bucket.amazonaws.com",
        "https://$bucket.s3.eu-central-1.amazonaws.com.ua",
        "https://s3.eu-central-1.amazonaws.com/$bucket",
        "https://s3-eu-central-1.amazonaws.com/$bucket",
        "https://s3.amazonaws.com/$bucket",
        "https://eu-central-1.console.aws.amazon.com/s3/buckets/$bucket",
        "https://eu-central-1.console.aws.amazon.com/s3/buckets/$bucket?region=eu-central-1",
        "https://s3.console.aws.amazon.com/s3/buckets/$bucket",
        "https://console.aws.amazon.com/s3/buckets/$bucket",
        "https://account.r2.cloudflarestorage.com/$bucket",
        "https://$bucket.account.r2.cloudflarestorage.com",
        bucket
    )

    private fun checkIsPrivate(rawLink: String, privateBucket: String) = assertEquals(
        "$rawLink in $privateBucket",
        CdnPresentationModel.Private(
            id = 5,
            link = "https://api.example.com/signed_downloads/5",
            sizeKb = 7,
            mediaType = "application/pdf",
            cdnRawLink = rawLink
        ),
        createModel(rawLink).toCdnPresentationModel(createConfig(privateBucket))
    )

    private fun checkIsPublic(
        rawLink: String,
        privateBucket: String,
        link: String = "https://media.example.com/1/file.pdf"
    ) = assertEquals(
        "$rawLink in $privateBucket",
        CdnPresentationModel.Public(
            id = 5,
            link = link,
            sizeKb = 7,
            mediaType = "application/pdf",
            cdnRawLink = rawLink
        ),
        createModel(rawLink).toCdnPresentationModel(createConfig(privateBucket))
    )

    private fun createModel(rawLink: String) = CdnDomainModel(
        id = 5,
        cdnRawLink = rawLink,
        sizeKb = 7,
        mediaType = "application/pdf"
    )

    private fun createConfig(privateBucket: String) = CdnConfig(
        publicImageCdn = "https://images.example.com",
        publicMediaCdn = "https://media.example.com",
        privateMediaCdn = "https://private.example.com",
        privateMediaEndpoint = "https://api.example.com/signed_downloads",
        bucket = "https://app-general.s3.eu-central-1.amazonaws.com",
        tempBucket = "https://app-temp.s3.eu-central-1.amazonaws.com",
        privateBucket = privateBucket
    )
}