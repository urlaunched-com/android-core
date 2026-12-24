package com.urlaunched.android.design.ui.imagepicker

import android.Manifest
import android.app.Activity
import android.app.Application
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.provider.MediaStore
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.core.app.ActivityOptionsCompat
import androidx.core.content.FileProvider
import io.mockk.every
import io.mockk.mockkStatic
import io.mockk.slot
import io.mockk.unmockkStatic
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.concurrent.CountDownLatch

@RunWith(RobolectricTestRunner::class)
class ImagePickerTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val application: Application = RuntimeEnvironment.getApplication()
    private val registry = FakeActivityResultRegistry()
    private val photoFile = slot<File>()
    private val photoUri = Uri.parse("content://photo")
    private val pickedImages = mutableListOf<List<File>>()
    private val errors = mutableListOf<ImagePickerError>()
    private lateinit var imagePicker: ImagePicker

    // Without a provider in the manifest of the tests there is no real Uri for the photo
    @Before
    fun setUp() {
        mockkStatic(FileProvider::class)
        every { FileProvider.getUriForFile(any(), AUTHORITY, capture(photoFile)) } returns photoUri
        shadowOf(application).grantPermissions(Manifest.permission.CAMERA)
    }

    @After
    fun tearDown() {
        unmockkStatic(FileProvider::class)
    }

    @Test
    fun `picked image comes as a copy and is compressed`() {
        setImagePicker()
        val image = createJpeg(width = 40, height = 20)

        pickFromGallery(givenImage("1", image))

        val file = awaitImages().single()
        assertArrayEquals(byteArrayOf(0xFF.toByte(), 0xD8.toByte()), file.readBytes().copyOf(2))
        assertTrue(file.name.startsWith("compressed_"))
        assertEquals(listOf(file), cachedFiles())
        assertFalse(imagePicker.isProcessing)
    }

    @Test
    fun `image stays as it is without a compression`() {
        setImagePicker(compression = null)

        pickFromGallery(givenImage("1.png", "content".toByteArray()))

        val file = awaitImages().single()
        assertEquals("content", file.readText())
        assertEquals("png", file.extension)
    }

    @Test
    fun `only the allowed number of images is taken`() {
        setImagePicker(maxImages = 2, compression = null)

        pickFromGallery(*(1..3).map { givenImage("$it", "$it".toByteArray()) }.toTypedArray())

        assertEquals(listOf("1", "2"), awaitImages().map { it.readText() })
    }

    @Test
    fun `images without an error are taken and each kind of error is told once`() {
        setImagePicker(maxImages = 5, maxFileSizeBytes = 5_000)

        pickFromGallery(
            givenImage("large", ByteArray(5_001)),
            givenImage("empty", ByteArray(0)),
            givenImage("good", createJpeg(width = 40, height = 20)),
            givenImage("broken", "no image".toByteArray()),
            givenImage("empty too", ByteArray(0))
        )

        assertEquals(1, awaitImages().size)
        assertEquals(
            listOf(
                ImagePickerError.TooLarge(maxFileSizeBytes = 5_000),
                ImagePickerError.FileAccessFailed,
                ImagePickerError.CompressionFailed
            ),
            errors
        )
        assertEquals(pickedImages.single(), cachedFiles())
    }

    @Test
    fun `nothing happens when the user picks nothing`() {
        setImagePicker()

        composeRule.runOnIdle { imagePicker.pickFromGallery() }
        composeRule.runOnIdle { registry.answer(Activity.RESULT_CANCELED) }
        composeRule.waitForIdle()

        assertEquals(emptyList<Any>(), pickedImages + errors)
    }

    @Test
    fun `photo is taken into the file given to the camera`() {
        setImagePicker(compression = null)

        composeRule.runOnIdle { imagePicker.takePhoto() }

        assertEquals(MediaStore.ACTION_IMAGE_CAPTURE, registry.lastIntent?.action)
        assertEquals(photoUri, registry.lastIntent?.getParcelableExtra(MediaStore.EXTRA_OUTPUT, Uri::class.java))
        answerWithPhoto()
        assertEquals(listOf(photoFile.captured), awaitImages())
        assertEquals("photo", photoFile.captured.readText())
    }

    @Test
    fun `photo is taken after the process was ended behind the camera`() {
        val restorationTester = StateRestorationTester(composeRule)
        restorationTester.setContent { ImagePickerContent(compression = null) }
        composeRule.runOnIdle { imagePicker.takePhoto() }

        restorationTester.emulateSavedInstanceStateRestore()
        answerWithPhoto()

        assertEquals(listOf(photoFile.captured), awaitImages())
    }

    @Test
    fun `images are taken once if the screen is recreated while they are copied`() {
        val restorationTester = StateRestorationTester(composeRule)
        restorationTester.setContent { ImagePickerContent(compression = null) }
        val isScreenRecreated = CountDownLatch(1)
        val uri = Uri.parse("content://images/slow")
        shadowOf(application.contentResolver).registerInputStreamSupplier(uri) {
            isScreenRecreated.await()
            "content".byteInputStream()
        }

        pickFromGallery(uri)
        composeRule.runOnIdle { assertTrue(imagePicker.isProcessing) }
        restorationTester.emulateSavedInstanceStateRestore()
        isScreenRecreated.countDown()

        assertEquals("content", awaitImages().single().readText())
        composeRule.waitForIdle()
        assertEquals(1, pickedImages.size)
    }

    @Test
    fun `cancelled photo leaves no file`() {
        setImagePicker()

        composeRule.runOnIdle { imagePicker.takePhoto() }
        composeRule.runOnIdle { registry.answer(Activity.RESULT_CANCELED) }
        composeRule.waitForIdle()

        assertFalse(photoFile.captured.exists())
        assertEquals(emptyList<Any>(), pickedImages + errors)
    }

    @Test
    fun `compressed photo replaces the one of the camera`() {
        setImagePicker()

        composeRule.runOnIdle { imagePicker.takePhoto() }
        answerWithPhoto(createJpeg(width = 40, height = 20))

        assertTrue(awaitImages().single().exists())
        assertFalse(photoFile.captured.exists())
    }

    @Test
    fun `camera opens after the user grants the permission`() {
        shadowOf(application).denyPermissions(Manifest.permission.CAMERA)
        setImagePicker()

        composeRule.runOnIdle { imagePicker.takePhoto() }
        assertTrue(registry.lastContract is RequestPermission)
        composeRule.runOnIdle { registry.dispatchResult(registry.lastRequestCode, true) }

        composeRule.runOnIdle { assertEquals(MediaStore.ACTION_IMAGE_CAPTURE, registry.lastIntent?.action) }
    }

    @Test
    fun `refused permission is an error`() {
        shadowOf(application).denyPermissions(Manifest.permission.CAMERA)
        setImagePicker()

        composeRule.runOnIdle { imagePicker.takePhoto() }
        composeRule.runOnIdle { registry.dispatchResult(registry.lastRequestCode, false) }

        composeRule.runOnIdle { assertEquals(listOf(ImagePickerError.CameraPermissionDenied), errors) }
    }

    @Test
    fun `missing camera app or gallery is an error`() {
        setImagePicker()
        registry.hasApps = false

        composeRule.runOnIdle { imagePicker.takePhoto() }
        composeRule.runOnIdle { imagePicker.pickFromGallery() }

        composeRule.runOnIdle {
            assertEquals(listOf(ImagePickerError.AppNotFound, ImagePickerError.AppNotFound), errors)
        }
        assertFalse(photoFile.captured.exists())
    }

    @Test
    fun `preview needs no activity`() {
        composeRule.setContent {
            CompositionLocalProvider(LocalInspectionMode provides true) { ImagePickerContent() }
        }

        composeRule.runOnIdle { imagePicker.takePhoto() }

        assertEquals(null, registry.lastContract)
    }

    private fun setImagePicker(
        maxImages: Int = 1,
        maxFileSizeBytes: Long = Long.MAX_VALUE,
        compression: ImageCompression? = ImageCompression()
    ) {
        composeRule.setContent { ImagePickerContent(maxImages, maxFileSizeBytes, compression) }
    }

    @Composable
    private fun ImagePickerContent(
        maxImages: Int = 1,
        maxFileSizeBytes: Long = Long.MAX_VALUE,
        compression: ImageCompression? = ImageCompression()
    ) {
        CompositionLocalProvider(LocalActivityResultRegistryOwner provides registry) {
            imagePicker = rememberImagePicker(
                fileProviderAuthority = AUTHORITY,
                onImagesPicked = { pickedImages += it },
                onError = { errors += it },
                maxImages = maxImages,
                maxFileSizeBytes = maxFileSizeBytes,
                compression = compression
            )
        }
    }

    private fun givenImage(name: String, content: ByteArray): Uri {
        val uri = Uri.parse("content://images/").buildUpon().appendPath(name).build()
        shadowOf(application.contentResolver).registerInputStreamSupplier(uri) { content.inputStream() }
        return uri
    }

    private fun createJpeg(width: Int, height: Int): ByteArray {
        val output = ByteArrayOutputStream()
        Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.JPEG, 100, output)
        return output.toByteArray()
    }

    private fun pickFromGallery(vararg uris: Uri) {
        composeRule.runOnIdle { imagePicker.pickFromGallery() }
        composeRule.runOnIdle {
            val clipData = ClipData.newRawUri("", uris.first())
            uris.drop(1).forEach { clipData.addItem(ClipData.Item(it)) }
            registry.answer(Activity.RESULT_OK, Intent().setData(uris.first()).apply { this.clipData = clipData })
        }
    }

    private fun answerWithPhoto(content: ByteArray = "photo".toByteArray()) {
        photoFile.captured.writeBytes(content)
        composeRule.runOnIdle { registry.answer(Activity.RESULT_OK) }
    }

    private fun awaitImages(): List<File> {
        composeRule.waitForIdle()
        composeRule.waitUntil(timeoutMillis = 10_000) { pickedImages.isNotEmpty() }
        return pickedImages.first()
    }

    private fun cachedFiles() = application.cacheDir.listFiles()?.filter { it.isFile }

    private class FakeActivityResultRegistry : ActivityResultRegistry(), ActivityResultRegistryOwner {
        override val activityResultRegistry: ActivityResultRegistry = this

        var hasApps = true
        var lastRequestCode = 0
        var lastContract: ActivityResultContract<*, *>? = null
        var lastIntent: Intent? = null

        override fun <I, O> onLaunch(
            requestCode: Int,
            contract: ActivityResultContract<I, O>,
            input: I,
            options: ActivityOptionsCompat?
        ) {
            if (!hasApps) throw ActivityNotFoundException()

            lastRequestCode = requestCode
            lastContract = contract
            lastIntent = contract.createIntent(RuntimeEnvironment.getApplication(), input)
        }

        fun answer(resultCode: Int, data: Intent? = null) {
            dispatchResult(lastRequestCode, resultCode, data)
        }
    }

    private companion object {
        const val AUTHORITY = "com.example.provider"
    }
}