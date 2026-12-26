package com.urlaunched.android.design.ui.image

import android.content.Context
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import coil3.ColorImage
import coil3.ImageLoader
import coil3.decode.DataSource
import coil3.intercept.Interceptor
import coil3.request.SuccessResult
import com.urlaunched.android.cdn.models.presentation.CdnConfig
import com.urlaunched.android.cdn.models.presentation.image.CdnImage2PresentationModel
import com.urlaunched.android.cdn.models.presentation.image.CdnImagePresentationModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.util.Base64

@RunWith(RobolectricTestRunner::class)
class UrlImageTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val cdnConfig = CdnConfig(
        publicMediaCdn = "https://media.test",
        publicImageCdn = "https://images.test",
        privateMediaCdn = "https://private.test",
        privateMediaEndpoint = "https://private.test",
        bucket = "bucket",
        tempBucket = "temp",
        privateBucket = "private"
    )
    private val cdnModel = CdnImage2PresentationModel(
        id = 1,
        sizeKb = null,
        mediaType = null,
        cdnRawLink = "https://bucket.test/key.png",
        cdnConfig = cdnConfig
    )
    private val publicModel = CdnImagePresentationModel.Public(
        id = 1,
        sizeKb = null,
        mediaType = null,
        cdnRawLink = "https://bucket.test/key.png",
        cdnConfig = cdnConfig
    )
    private val requests = mutableListOf<String>()
    private var errors = 0

    @Test
    fun `measured size goes into the link and is no error before it is known`() {
        setImage(Modifier.requiredSize(width = 300.dp, height = 200.dp))

        assertEquals(listOf("https://images.test/key.png?width=300&height=200"), requests)
        assertEquals(0, errors)
    }

    @Test
    fun `size of a huge image is limited and keeps the ratio`() {
        setImage(Modifier.requiredSize(width = 8_192.dp, height = 2_048.dp))

        assertEquals(listOf("https://images.test/key.png?width=4096&height=1024"), requests)
    }

    @Test
    fun `height does not limit an image that is requested by its width`() {
        setImage(
            modifier = Modifier.requiredSize(width = 1_000.dp, height = 20_000.dp),
            model = publicModel,
            scale = ContentScale.FillWidth
        )

        val edits = String(Base64.getDecoder().decode(requests.single().substringAfterLast('/')))
        assertTrue(edits, edits.contains("\"width\":1000"))
    }

    @Test
    fun `null model is an error`() {
        setImage(Modifier.requiredSize(100.dp), model = null)

        assertEquals(1, errors)
    }

    private fun setImage(modifier: Modifier, model: Any? = cdnModel, scale: ContentScale = ContentScale.Crop) {
        val imageLoader = ImageLoader.Builder(ApplicationProvider.getApplicationContext<Context>())
            .components {
                add(
                    Interceptor { chain ->
                        requests += chain.request.data.toString()
                        SuccessResult(ColorImage(), chain.request, DataSource.MEMORY)
                    }
                )
            }
            .build()
        composeRule.setContent {
            UrlImage(
                modifier = modifier,
                model = model,
                scale = scale,
                imageLoader = imageLoader,
                onError = { errors++ }
            )
        }
        composeRule.waitForIdle()
    }
}