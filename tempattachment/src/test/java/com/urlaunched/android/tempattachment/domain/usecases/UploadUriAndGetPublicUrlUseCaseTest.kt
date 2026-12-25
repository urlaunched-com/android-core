package com.urlaunched.android.tempattachment.domain.usecases

import android.content.ContentResolver
import android.net.Uri
import com.urlaunched.android.common.files.MediaType
import com.urlaunched.android.common.response.ErrorData
import com.urlaunched.android.common.response.Response
import com.urlaunched.android.tempattachment.domain.repository.TempAttachmentsRepository
import com.urlaunched.android.tempattachment.models.domain.TempAttachmentsDomainModel
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UploadUriAndGetPublicUrlUseCaseTest {
    private val resolver = mockk<ContentResolver> { every { query(any(), any(), any(), any(), any()) } returns null }
    private val uri = mockk<Uri> { every { lastPathSegment } returns "photo.png" }
    private val repository = mockk<TempAttachmentsRepository>()
    private val upload = UploadUriAndGetPublicUrlUseCase(
        tempAttachmentsRepository = repository,
        context = mockk { every { contentResolver } returns resolver }
    )
    private val mediaType = object : MediaType {
        override val mimeType = "image/png"
        override val extraMimeTypes = emptyList<String>()
    }

    @Test
    fun `returns the public url of the uploaded file`() {
        coEvery { repository.getPresignedAndPublicUrl("photo.png", false) } returns
            Response.Success(TempAttachmentsDomainModel(publicUrl = "public", presignedUrl = "presigned"))
        coEvery { repository.uploadFileToPresignedUrl(mediaType, uri, "presigned") } returns Response.Success(Unit)

        assertEquals(Response.Success("public"), runBlocking { upload(mediaType, uri) })
    }

    @Test
    fun `error of the upload keeps the HTTP code`() {
        val error = Response.Error<Unit>(ErrorData(code = 403, message = "Forbidden"))
        coEvery { repository.getPresignedAndPublicUrl("photo.png", false) } returns
            Response.Success(TempAttachmentsDomainModel(publicUrl = "public", presignedUrl = "presigned"))
        coEvery { repository.uploadFileToPresignedUrl(mediaType, uri, "presigned") } returns error

        assertEquals(Response.Error<String>(error.error), runBlocking { upload(mediaType, uri) })
    }

    @Test
    fun `uri without access is an error`() {
        every { resolver.query(any(), any(), any(), any(), any()) } throws SecurityException("no access")

        assertTrue(runBlocking { upload(mediaType, uri) } is Response.Error)
    }
}