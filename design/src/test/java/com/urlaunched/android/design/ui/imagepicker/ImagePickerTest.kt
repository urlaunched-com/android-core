package com.urlaunched.android.design.ui.imagepicker

import android.Manifest
import android.app.Activity
import android.app.Application
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Intent
import android.database.Cursor
import android.graphics.Bitmap
import android.net.Uri
import android.os.Looper
import android.provider.MediaStore
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.LocalSaveableStateRegistry
import androidx.compose.runtime.saveable.SaveableStateRegistry
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.core.app.ActivityOptionsCompat
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.urlaunched.android.common.compression.CompressImageUtil
import io.mockk.every
import io.mockk.mockkObject
import io.mockk.mockkStatic
import io.mockk.slot
import io.mockk.unmockkAll
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowContentResolver
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.concurrent.CountDownLatch

@RunWith(RobolectricTestRunner::class)
class ImagePickerTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val application: Application = RuntimeEnvironment.getApplication()
    private val registry = FakeActivityResultRegistry()
    private val screen = FakeScreen()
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
        unmockkAll()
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

        pickFromGallery(givenSlowImage(isScreenRecreated))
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
    fun `provider that fails and a lack of memory are errors`() {
        setImagePicker(maxImages = 2)
        mockkObject(CompressImageUtil)
        every { CompressImageUtil.compressImage(any<File>(), any(), any(), any(), any(), any()) } throws OutOfMemoryError()
        ShadowContentResolver.registerProviderInternal(PROTECTED_AUTHORITY, ProtectedProvider())

        pickFromGallery(Uri.parse("content://$PROTECTED_AUTHORITY/1"), givenImage("2", createJpeg(40, 20)))
        waitUntil { errors.isNotEmpty() }

        assertEquals(listOf(ImagePickerError.FileAccessFailed, ImagePickerError.CompressionFailed), errors)
        assertEquals(emptyList<File>(), cachedFiles())
    }

    @Test
    fun `at least one image can be picked`() {
        assertThrows(IllegalArgumentException::class.java) { setImagePicker(maxImages = 0) }
    }

    @Test
    fun `more images than the system allows are limited`() {
        setImagePicker(maxImages = MediaStore.getPickImagesMaxLimit() + 1)

        composeRule.runOnIdle { imagePicker.pickFromGallery() }

        assertEquals(
            MediaStore.getPickImagesMaxLimit(),
            registry.lastIntent?.getIntExtra(MediaStore.EXTRA_PICK_IMAGES_MAX, 0)
        )
    }

    @Test
    fun `second tap does nothing while something is open`() {
        val restorationTester = StateRestorationTester(composeRule)
        restorationTester.setContent { ImagePickerContent() }
        val open = listOf<() -> Unit>(
            { imagePicker.pickFromGallery() },
            { imagePicker.takePhoto() },
            {
                shadowOf(application).denyPermissions(Manifest.permission.CAMERA)
                imagePicker.takePhoto()
            }
        )

        open.forEachIndexed { index, openOne ->
            composeRule.runOnIdle(openOne)
            composeRule.runOnIdle { imagePicker.takePhoto() }
            restorationTester.emulateSavedInstanceStateRestore()
            composeRule.runOnIdle { imagePicker.pickFromGallery() }

            composeRule.runOnIdle { assertEquals(index + 1, registry.launches) }
            composeRule.runOnIdle { registry.answer(Activity.RESULT_CANCELED) }
        }
    }

    @Test
    fun `second tap does nothing while images are processed`() {
        setImagePicker(compression = null)
        val isTapped = CountDownLatch(1)

        pickFromGallery(givenSlowImage(isTapped))
        composeRule.runOnIdle { imagePicker.pickFromGallery() }
        composeRule.runOnIdle { imagePicker.takePhoto() }
        isTapped.countDown()

        awaitImages()
        assertEquals(1, registry.launches)
    }

    @Test
    fun `cancelled processing leaves no files`() {
        val restorationTester = StateRestorationTester(composeRule)
        restorationTester.setContent { ImagePickerContent(maxImages = 2) }
        val isScreenRecreated = CountDownLatch(1)

        pickFromGallery(givenImage("1", createJpeg(40, 20)), givenSlowImage(isScreenRecreated, createJpeg(40, 20)))
        waitUntil { cachedFiles().any { it.name.startsWith("compressed_") } }
        restorationTester.emulateSavedInstanceStateRestore()
        isScreenRecreated.countDown()

        val images = awaitImages()
        assertEquals(2, images.size)
        waitUntil { cachedFiles().size <= 2 }
        assertEquals(images.toSet(), cachedFiles().toSet())
    }

    @Test
    fun `images arrive once when the process ends in the background`() {
        val isStopped = CountDownLatch(1)
        var savedState by mutableStateOf<Map<String, List<Any?>>?>(null)
        var isShown by mutableStateOf(true)
        lateinit var stateRegistry: SaveableStateRegistry
        composeRule.setContent {
            if (isShown) {
                stateRegistry = remember { SaveableStateRegistry(savedState) { true } }
                CompositionLocalProvider(LocalSaveableStateRegistry provides stateRegistry) {
                    ImagePickerContent(compression = null)
                }
            }
        }

        pickFromGallery(givenSlowImage(isStopped))
        composeRule.runOnIdle { screen.registry.currentState = Lifecycle.State.CREATED }
        val state = composeRule.runOnIdle { stateRegistry.performSave().mapValues { (_, values) -> values.map(::copy) } }
        isStopped.countDown()
        waitUntil { cachedFiles().any { it.length() > 0 } }
        composeRule.waitForIdle()
        assertEquals(0, pickedImages.size)

        composeRule.runOnIdle { isShown = false }
        composeRule.runOnIdle {
            savedState = state
            isShown = true
            screen.registry.currentState = Lifecycle.State.RESUMED
        }

        val images = awaitImages()
        // The first copy is deleted when its own thread has ended, that can be later
        waitUntil { cachedFiles().size == 1 }
        assertEquals(images, cachedFiles())
        composeRule.waitForIdle()
        assertEquals(1, pickedImages.size)
    }

    @Test
    fun `photo stays until its result arrives`() {
        val photo = File(application.cacheDir, "photo.jpg").apply { writeBytes(createJpeg(40, 20)) }

        val result = runBlocking { loadImages(application, listOf(photo.toUri()), Long.MAX_VALUE, ImageCompression()) }

        assertTrue(result.images.single() != photo)
        assertTrue(photo.exists())
    }

    @Test
    fun `picker works again after a missing app`() {
        setImagePicker()
        registry.hasApps = false

        repeat(2) { composeRule.runOnIdle { imagePicker.pickFromGallery() } }
        repeat(2) { composeRule.runOnIdle { imagePicker.takePhoto() } }

        composeRule.runOnIdle { assertEquals(4, errors.size) }
    }

    @Test
    fun `photo that waits in the background survives a recreated screen`() {
        val restorationTester = StateRestorationTester(composeRule)
        restorationTester.setContent { ImagePickerContent(compression = null) }

        composeRule.runOnIdle { imagePicker.takePhoto() }
        composeRule.runOnIdle { screen.registry.currentState = Lifecycle.State.CREATED }
        answerWithPhoto()
        val end = System.currentTimeMillis() + 500
        waitUntil { System.currentTimeMillis() > end }
        restorationTester.emulateSavedInstanceStateRestore()
        composeRule.runOnIdle { screen.registry.currentState = Lifecycle.State.RESUMED }

        assertEquals("photo", awaitImages().single().readText())
    }

    @Test
    fun `picker stays the same object`() {
        var maxFileSizeBytes by mutableLongStateOf(1)
        composeRule.setContent { ImagePickerContent(maxFileSizeBytes = maxFileSizeBytes) }
        val firstPicker = composeRule.runOnIdle { imagePicker }

        maxFileSizeBytes = 2
        composeRule.waitForIdle()

        assertSame(firstPicker, imagePicker)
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
        CompositionLocalProvider(
            LocalActivityResultRegistryOwner provides registry,
            LocalLifecycleOwner provides screen
        ) {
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

    private fun givenSlowImage(isReady: CountDownLatch, content: ByteArray = "content".toByteArray()): Uri {
        val uri = Uri.parse("content://images/slow")
        shadowOf(application.contentResolver).registerInputStreamSupplier(uri) {
            isReady.await()
            content.inputStream()
        }
        return uri
    }

    // A state that is saved for real does not see later changes
    private fun copy(value: Any?) = if (value is MutableState<*>) mutableStateOf(value.value) else value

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
        waitUntil { pickedImages.isNotEmpty() }
        return pickedImages.first()
    }

    // The images come from another thread, and the rule does not run what they post to the main one
    private fun waitUntil(condition: () -> Boolean) {
        composeRule.waitForIdle()
        composeRule.waitUntil(timeoutMillis = 10_000) {
            shadowOf(Looper.getMainLooper()).idle()
            condition()
        }
    }

    private fun cachedFiles() = application.cacheDir.listFiles().orEmpty().filter { it.isFile }

    private class FakeScreen : LifecycleOwner {
        val registry = LifecycleRegistry(this).apply { currentState = Lifecycle.State.RESUMED }
        override val lifecycle: Lifecycle = registry
    }

    private class ProtectedProvider : ContentProvider() {
        override fun query(
            uri: Uri,
            projection: Array<out String>?,
            selection: String?,
            selectionArgs: Array<out String>?,
            sortOrder: String?
        ): Cursor = throw SecurityException("Permission Denial")

        override fun onCreate() = true
        override fun getType(uri: Uri): String? = null
        override fun insert(uri: Uri, values: ContentValues?): Uri? = null
        override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?) = 0
        override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?) = 0
    }

    private class FakeActivityResultRegistry : ActivityResultRegistry(), ActivityResultRegistryOwner {
        override val activityResultRegistry: ActivityResultRegistry = this

        var hasApps = true
        var launches = 0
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

            launches++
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
        const val PROTECTED_AUTHORITY = "com.example.protected"
    }
}