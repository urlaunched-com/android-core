package com.urlaunched.android.cdn.models.remote.cdn

import org.junit.Assert.assertEquals
import org.junit.Test

class CdnRemoteModelTest {
    @Test
    fun `domain model is mapped back to the same remote model`() {
        val model = CdnRemoteModel(id = 1, mediaType = "image/png", mediaUrl = "https://example.com/1.png", sizeKb = 7)

        assertEquals(model, model.toDomainModel().toRemoteModel())
    }
}