package com.urlaunched.android.cdn.models.domain.cdn

import org.junit.Assert.assertEquals
import org.junit.Test

class CdnDomainModelTest {
    @Test
    fun `bucket and key of an S3 link`() {
        val model = createModel("https://app-general.s3.eu-central-1.amazonaws.com/1/2/photo.v2.jpg")

        assertEquals("app-general", model.bucket)
        assertEquals("1/2/photo.v2.jpg", model.objectKey)
    }

    @Test
    fun `bucket and key of an R2 link`() {
        val model = createModel("https://account.r2.cloudflarestorage.com/app-general/1/2/photo.v2.jpg")

        assertEquals("app-general", model.bucket)
        assertEquals("1/2/photo.v2.jpg", model.objectKey)
    }

    @Test
    fun `bucket and key of an R2 link with the bucket in the host`() {
        val model = createModel("https://app-general.account.r2.cloudflarestorage.com/1/2/photo.v2.jpg")

        assertEquals("app-general", model.bucket)
        assertEquals("1/2/photo.v2.jpg", model.objectKey)
    }

    @Test
    fun `bucket and key of an R2 link with a jurisdiction`() {
        listOf(
            "https://account.eu.r2.cloudflarestorage.com/app-general/1/photo.jpg",
            "https://app-general.account.eu.r2.cloudflarestorage.com/1/photo.jpg",
            "https://ACCOUNT.R2.CLOUDFLARESTORAGE.COM/app-general/1/photo.jpg"
        ).forEach { link ->
            assertEquals(link, "app-general", createModel(link).bucket)
            assertEquals(link, "1/photo.jpg", createModel(link).objectKey)
        }
    }

    private fun createModel(link: String) = CdnDomainModel(id = 1, cdnRawLink = link, sizeKb = null, mediaType = null)
}