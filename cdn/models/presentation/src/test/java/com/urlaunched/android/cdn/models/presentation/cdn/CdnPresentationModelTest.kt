package com.urlaunched.android.cdn.models.presentation.cdn

import com.urlaunched.android.cdn.models.domain.cdn.CdnDomainModel
import com.urlaunched.android.cdn.models.presentation.CdnConfig
import org.junit.Assert.assertEquals
import org.junit.Test

class CdnPresentationModelTest {
    @Test
    fun `object of the private bucket never gets a public link`() {
        val rawLinks = listOf(
            "https://app-private.s3.eu-central-1.amazonaws.com/1/file.pdf",
            "https://app-private.s3.amazonaws.com/1/file.pdf",
            "https://app-private.s3-eu-central-1.amazonaws.com/1/file.pdf",
            "https://s3.eu-central-1.amazonaws.com/app-private/1/file.pdf",
            "https://account.r2.cloudflarestorage.com/app-private/1/file.pdf"
        )
        val privateBuckets = listOf(
            "https://app-private.s3.eu-central-1.amazonaws.com",
            "https://app-private.s3.eu-central-1.amazonaws.com/",
            "https://app-private.s3.amazonaws.com",
            "https://app-private.amazonaws.com",
            "https:///app-private.amazonaws.com",
            "https://eu-central-1.console.aws.amazon.com/s3/buckets/app-private",
            "https://eu-central-1.console.aws.amazon.com/s3/buckets/app-private?region=eu-central-1",
            "https://s3.console.aws.amazon.com/s3/buckets/app-private",
            "https://app-private.s3.eu-central-1.amazonaws.com.ua",
            "https://account.r2.cloudflarestorage.com/app-private",
            "app-private"
        )

        rawLinks.forEach { rawLink ->
            privateBuckets.forEach { privateBucket ->
                assertEquals(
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
            }
        }
    }

    @Test
    fun `object of another bucket gets a public link`() {
        val rawLinks = listOf(
            "https://app-general.s3.eu-central-1.amazonaws.com/1/file.pdf",
            "https://app-general.s3.amazonaws.com/1/file.pdf",
            "https://account.r2.cloudflarestorage.com/app-general/1/file.pdf",
            "https://app-private-previews.s3.eu-central-1.amazonaws.com/1/file.pdf"
        )
        val privateBuckets = listOf(
            "https://app-private.s3.eu-central-1.amazonaws.com",
            "https://app-private.amazonaws.com",
            "https://eu-central-1.console.aws.amazon.com/s3/buckets/app-private",
            "https://account.r2.cloudflarestorage.com/app-private"
        )

        rawLinks.forEach { rawLink ->
            privateBuckets.forEach { privateBucket ->
                assertEquals(
                    "$rawLink in $privateBucket",
                    CdnPresentationModel.Public(
                        id = 5,
                        link = "https://media.example.com/1/file.pdf",
                        sizeKb = 7,
                        mediaType = "application/pdf",
                        cdnRawLink = rawLink
                    ),
                    createModel(rawLink).toCdnPresentationModel(createConfig(privateBucket))
                )
            }
        }
    }

    @Test
    fun `everything is private when the private bucket is not set`() {
        val model = createModel("https://app-general.s3.amazonaws.com/1/file.pdf").toCdnPresentationModel(createConfig(""))

        assertEquals("https://api.example.com/signed_downloads/5", model.link)
    }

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