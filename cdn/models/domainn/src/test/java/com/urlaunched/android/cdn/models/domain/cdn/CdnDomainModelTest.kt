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

    private fun createModel(link: String) = CdnDomainModel(id = 1, cdnRawLink = link, sizeKb = null, mediaType = null)
}