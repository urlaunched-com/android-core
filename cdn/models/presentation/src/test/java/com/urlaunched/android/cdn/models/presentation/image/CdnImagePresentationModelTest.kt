package com.urlaunched.android.cdn.models.presentation.image

import com.urlaunched.android.cdn.models.domain.cdn.CdnDomainModel
import com.urlaunched.android.cdn.models.presentation.CdnConfig
import com.urlaunched.android.cdn.models.presentation.image.transform.Edits
import com.urlaunched.android.cdn.models.presentation.image.transform.Resize
import com.urlaunched.android.cdn.models.presentation.utils.SensitiveApi
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64

@OptIn(SensitiveApi::class)
class CdnImagePresentationModelTest {
    private val config = CdnConfig(
        publicImageCdn = "https://images.example.com",
        publicMediaCdn = "https://media.example.com",
        privateMediaCdn = "https://private.example.com",
        privateMediaEndpoint = "https://api.example.com/signed_downloads",
        bucket = "https://app-general.s3.eu-central-1.amazonaws.com",
        tempBucket = "https://app-temp.s3.eu-central-1.amazonaws.com",
        privateBucket = "https://app-private.s3.eu-central-1.amazonaws.com"
    )
    private val edits = Edits(resize = Resize(width = 100, height = 200))

    @Test
    fun `links of an S3 image`() = checkLinks("https://app-general.s3.eu-central-1.amazonaws.com/1/photo.jpg")

    @Test
    fun `links of an R2 image`() = checkLinks("https://account.r2.cloudflarestorage.com/app-general/1/photo.jpg")

    // The image handler reads plain Base64, so the text is not changed to the version for links
    @Test
    fun `resized link has plain Base64`() {
        val image = createPublicImage("https://app-general.s3.amazonaws.com/???~~~.jpg")

        val encoded = image.resizedLink(edits).removePrefix("https://images.example.com/")

        assertTrue(encoded, encoded.contains("/") && encoded.contains("+"))
        assertTrue(String(Base64.getDecoder().decode(encoded)).contains("???~~~.jpg"))
    }

    @Test
    fun `private image has the link of the endpoint`() {
        val image = createModel("https://app-private.s3.eu-central-1.amazonaws.com/1/photo.jpg")
            .toCdnPrivateImagePresentationModel(config)

        assertEquals("https://api.example.com/signed_downloads/5", image.link)
    }

    @Test
    fun `image of the private bucket does not get a public link`() {
        val model = createModel("https://app-private.s3.eu-central-1.amazonaws.com/1/photo.jpg")

        assertEquals(model.toCdnPrivateImagePresentationModel(config), model.toCdnImagePresentationModel(config))
    }

    @Test
    fun `image is public when the app has no private bucket`() {
        val image = createModel("https://app-general.s3.eu-central-1.amazonaws.com/1/photo.jpg")
            .toCdnImagePresentationModel(config.copy(privateBucket = ""))

        assertTrue(image is CdnImagePresentationModel.Public)
    }

    @Test
    fun `public image survives serialization`() {
        val image: CdnImagePresentationModel =
            createPublicImage("https://account.r2.cloudflarestorage.com/app-general/1/photo.jpg")

        assertEquals(image, Json.decodeFromString<CdnImagePresentationModel>(Json.encodeToString(image)))
    }

    private fun checkLinks(rawLink: String) {
        val image = createPublicImage(rawLink)
        val json = String(Base64.getDecoder().decode(image.resizedLink(edits).substringAfterLast("/")))

        assertEquals("https://media.example.com/1/photo.jpg", image.originalLink())
        assertEquals(
            """{"bucket":"app-general","key":"1/photo.jpg","edits":{"resize":{"width":100,"height":200}}}""",
            json
        )
        assertEquals(
            "https://media.example.com/1/photo.jpg",
            createModel(rawLink).toCdnImage2PresentationModel(config).originalLink()
        )
    }

    private fun createPublicImage(rawLink: String) =
        createModel(rawLink).toCdnImagePresentationModel(config) as CdnImagePresentationModel.Public

    private fun createModel(rawLink: String) =
        CdnDomainModel(id = 5, cdnRawLink = rawLink, sizeKb = 7, mediaType = "image/jpeg")
}