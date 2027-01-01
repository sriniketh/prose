package com.sriniketh.feature_addhighlight

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.core.app.ActivityOptionsCompat
import androidx.core.net.toFile
import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.sriniketh.core_design.ui.theme.AppTheme
import com.sriniketh.core_platform.FileSource
import java.io.ByteArrayOutputStream
import java.io.File
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CaptureAndCropImageScreenTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext

    @get:Rule
    val temporaryFolder = TemporaryFolder(context.cacheDir)

    private val fileSource by lazy { TemporaryFileSource(temporaryFolder.root) }
    private val capturedImageUris = mutableListOf<Uri>()
    private var goBackCount = 0

    @Test
    fun whenCameraIsCancelledThenGoBackIsCalled() {
        val camera = FakeCamera { null }
        setScreen(camera)

        composeTestRule.waitForIdle()

        assertEquals(1, goBackCount)
        composeTestRule.onNodeWithTag("AddHighlightCropImageScreen").assertDoesNotExist()
    }

    @Test
    fun whenCapturedPhotoIsCroppedThenCroppedImageIsHandedOffInItsOwnFile() {
        val camera = FakeCamera { jpegBytes() }
        setScreen(camera)

        cropPhoto()
        composeTestRule.waitUntil(TIMEOUT_MILLIS) { capturedImageUris.isNotEmpty() }

        val croppedImageUri = capturedImageUris.single()
        assertNotEquals(camera.photoUris.single(), croppedImageUri)
        assertNotNull(BitmapFactory.decodeFile(croppedImageUri.toFile().path))
        assertEquals(0, goBackCount)
    }

    @Test
    fun whenPhotoCannotBeDecodedThenRetakingItLaunchesCameraAgainAndRecovers() {
        val photos = ArrayDeque(listOf("not an image".toByteArray(), jpegBytes()))
        val camera = FakeCamera { photos.removeFirst() }
        setScreen(camera)

        composeTestRule.waitUntil(TIMEOUT_MILLIS) {
            composeTestRule.onAllNodes(hasText("Error loading photo.")).fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithText("Retake photo").performClick()
        waitUntilPhotoIsLoaded()

        composeTestRule.onNodeWithText("Error loading photo.").assertDoesNotExist()
        assertEquals(2, camera.photoUris.size)
        assertEquals(1, camera.photoUris.distinct().size)
    }

    @Test
    fun whenCroppedImageCannotBeSavedThenErrorSnackbarIsShownOnCropScreen() {
        setScreen(FakeCamera { jpegBytes() })
        waitUntilPhotoIsLoaded()
        fileSource.directory = File(temporaryFolder.root, "missing")

        cropPhoto()
        composeTestRule.waitUntil(TIMEOUT_MILLIS) {
            composeTestRule.onAllNodes(hasText("Error cropping image. Please try again."))
                .fetchSemanticsNodes().isNotEmpty()
        }

        composeTestRule.onNodeWithTag("AddHighlightCropImageScreen").assertIsDisplayed()
        assertTrue(capturedImageUris.isEmpty())
    }

    private fun setScreen(camera: FakeCamera) {
        val viewModel = CaptureAndCropImageViewModel(
            fileSource = fileSource,
            getRotatedBitmapUseCase = GetRotatedBitmapUseCase(context, Dispatchers.IO),
            saveCroppedImageUseCase = SaveCroppedImageUseCase(context, fileSource, Dispatchers.IO),
            savedStateHandle = SavedStateHandle(),
            ioDispatcher = Dispatchers.IO
        )
        composeTestRule.setContent {
            CompositionLocalProvider(LocalActivityResultRegistryOwner provides camera) {
                AppTheme {
                    CaptureAndCropImageScreen(
                        viewModel = viewModel,
                        onImageCaptured = { capturedImageUris.add(it) },
                        goBack = { goBackCount++ }
                    )
                }
            }
        }
    }

    private fun cropPhoto() {
        waitUntilPhotoIsLoaded()
        composeTestRule.onNodeWithContentDescription("Done cropping button").performClick()
    }

    private fun waitUntilPhotoIsLoaded() {
        composeTestRule.waitUntil(TIMEOUT_MILLIS) {
            composeTestRule.onAllNodes(hasContentDescription("Done cropping button") and isEnabled())
                .fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun jpegBytes(): ByteArray = ByteArrayOutputStream().use { outputStream ->
        Bitmap.createBitmap(200, 200, Bitmap.Config.ARGB_8888)
            .compress(Bitmap.CompressFormat.JPEG, 100, outputStream)
        outputStream.toByteArray()
    }

    private companion object {
        const val TIMEOUT_MILLIS = 10_000L
    }
}

private class TemporaryFileSource(var directory: File) : FileSource {

    override fun createNewFile(fileName: String): Uri = Uri.fromFile(File(directory, fileName))

    override suspend fun writeToFile(fileName: String, content: String): Uri =
        Uri.fromFile(File(directory, fileName).apply { writeText(content) })

    override suspend fun deleteFile(uri: Uri): Boolean = uri.toFile().delete()
}

private class FakeCamera(private val takePhoto: () -> ByteArray?) : ActivityResultRegistryOwner {

    val photoUris = mutableListOf<Uri>()

    override val activityResultRegistry = object : ActivityResultRegistry() {
        override fun <I, O> onLaunch(
            requestCode: Int,
            contract: ActivityResultContract<I, O>,
            input: I,
            options: ActivityOptionsCompat?
        ) {
            val photoUri = input as Uri
            photoUris.add(photoUri)
            val photo = takePhoto()
            if (photo != null) photoUri.toFile().writeBytes(photo)
            dispatchResult(requestCode, photo != null)
        }
    }
}
