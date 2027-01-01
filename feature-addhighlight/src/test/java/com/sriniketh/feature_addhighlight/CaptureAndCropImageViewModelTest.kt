package com.sriniketh.feature_addhighlight

import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModelStore
import app.cash.turbine.test
import com.sriniketh.feature_addhighlight.fakes.FakeFileSource
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import java.io.FileNotFoundException
import java.io.OutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CaptureAndCropImageViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var fakeFileSource: FakeFileSource
    private lateinit var savedStateHandle: SavedStateHandle
    private lateinit var getRotatedBitmapUseCase: GetRotatedBitmapUseCase
    private lateinit var saveCroppedImageUseCase: SaveCroppedImageUseCase
    private lateinit var contentResolver: ContentResolver
    private lateinit var context: Context
    private lateinit var viewModel: CaptureAndCropImageViewModel
    private lateinit var imageUri: Uri
    private val croppedImageUri = mockk<Uri>()
    private val rotatedBitmap = mockk<Bitmap>()
    private val croppedBitmap = mockk<Bitmap>()

    private fun buildViewModel(
        fileSource: FakeFileSource = fakeFileSource,
        savedStateHandle: SavedStateHandle = this.savedStateHandle
    ): CaptureAndCropImageViewModel = CaptureAndCropImageViewModel(
        fileSource = fileSource,
        getRotatedBitmapUseCase = getRotatedBitmapUseCase,
        saveCroppedImageUseCase = saveCroppedImageUseCase,
        savedStateHandle = savedStateHandle,
        ioDispatcher = testDispatcher
    )

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        fakeFileSource = FakeFileSource()
        savedStateHandle = SavedStateHandle()
        contentResolver = mockk()
        context = mockk()
        every { context.contentResolver } returns contentResolver
        getRotatedBitmapUseCase = mockk()
        coEvery { getRotatedBitmapUseCase(any()) } returns rotatedBitmap
        saveCroppedImageUseCase = SaveCroppedImageUseCase(context, fakeFileSource, testDispatcher)

        viewModel = buildViewModel()
        imageUri = (viewModel.screenState.value as CaptureAndCropImageScreenState.CaptureImage).imageUri
        every { contentResolver.openOutputStream(croppedImageUri) } returns mockk<OutputStream>(relaxed = true)
        every { croppedBitmap.compress(any(), any(), any()) } returns true
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `when initialized then state is capture image with a newly created file`() {
        val state = viewModel.screenState.value

        assertTrue(state is CaptureAndCropImageScreenState.CaptureImage)
        val captureImageState = state as CaptureAndCropImageScreenState.CaptureImage
        assertEquals(fakeFileSource.uriToReturnForNewFile, captureImageState.imageUri)
        assertTrue(fakeFileSource.createdFileNames.single().endsWith(".jpg"))
    }

    @Test
    fun `when initialized then created image uri is saved into saved state handle`() {
        val captureImageState =
            viewModel.screenState.value as CaptureAndCropImageScreenState.CaptureImage

        assertEquals(captureImageState.imageUri, savedStateHandle.get<Uri>("imageUri"))
    }

    @Test
    fun `when saved state handle already has an image uri then it is reused without creating a new file`() {
        val existingUri = mockk<Uri>()
        val restoredFileSource = FakeFileSource()
        val restoredSavedStateHandle = SavedStateHandle(mapOf("imageUri" to existingUri))
        val restoredViewModel = buildViewModel(
            fileSource = restoredFileSource,
            savedStateHandle = restoredSavedStateHandle
        )

        val state = restoredViewModel.screenState.value

        assertEquals(CaptureAndCropImageScreenState.CaptureImage(existingUri), state)
        assertTrue(restoredFileSource.createdFileNames.isEmpty())
    }

    private fun TestScope.captureAndLoadPhoto() {
        fakeFileSource.uriToReturnForNewFile = croppedImageUri
        viewModel.onImageCaptured()
        advanceUntilIdle()
    }

    @Test
    fun `when image captured then crop screen shows loading until photo is loaded`() = runTest {
        viewModel.onImageCaptured()

        assertEquals(
            CaptureAndCropImageScreenState.CropImage(photo = CropPhoto.Loading),
            viewModel.screenState.value
        )

        advanceUntilIdle()

        assertEquals(
            CaptureAndCropImageScreenState.CropImage(photo = CropPhoto.Loaded(rotatedBitmap)),
            viewModel.screenState.value
        )
    }

    @Test
    fun `when photo fails to load then retaking it returns to capture with same uri and recovers`() = runTest {
        coEvery { getRotatedBitmapUseCase(imageUri) } returns null
        captureAndLoadPhoto()

        assertEquals(
            CaptureAndCropImageScreenState.CropImage(photo = CropPhoto.LoadFailed),
            viewModel.screenState.value
        )

        viewModel.onRetakePhoto()

        assertEquals(CaptureAndCropImageScreenState.CaptureImage(imageUri), viewModel.screenState.value)

        coEvery { getRotatedBitmapUseCase(imageUri) } returns rotatedBitmap
        captureAndLoadPhoto()

        assertEquals(
            CaptureAndCropImageScreenState.CropImage(photo = CropPhoto.Loaded(rotatedBitmap)),
            viewModel.screenState.value
        )
    }

    @Test
    fun `when image cropped then cropped file is handed off and original is never written to`() = runTest {
        captureAndLoadPhoto()

        viewModel.onImageCropped(croppedBitmap)
        advanceUntilIdle()

        assertEquals(
            CaptureAndCropImageScreenState.ImageCapturedAndCropped(croppedImageUri),
            viewModel.screenState.value
        )
        verify(exactly = 0) { contentResolver.openOutputStream(imageUri) }
    }

    @Test
    fun `when saving cropped image throws then message is shown and retrying succeeds`() = runTest {
        every { contentResolver.openOutputStream(croppedImageUri) } throws FileNotFoundException()
        captureAndLoadPhoto()

        viewModel.effects.test {
            viewModel.onImageCropped(croppedBitmap)

            assertEquals(
                CaptureAndCropImageEffect.ShowMessage(R.string.crop_image_error_message),
                awaitItem()
            )
        }
        assertEquals(
            CaptureAndCropImageScreenState.CropImage(photo = CropPhoto.Loaded(rotatedBitmap)),
            viewModel.screenState.value
        )

        every { contentResolver.openOutputStream(croppedImageUri) } returns mockk<OutputStream>(relaxed = true)
        viewModel.onImageCropped(croppedBitmap)
        advanceUntilIdle()

        assertEquals(
            CaptureAndCropImageScreenState.ImageCapturedAndCropped(croppedImageUri),
            viewModel.screenState.value
        )
    }

    @Test
    fun `when image cropped again while saving then second crop is ignored`() = runTest {
        captureAndLoadPhoto()

        viewModel.onImageCropped(croppedBitmap)
        assertEquals(
            CaptureAndCropImageScreenState.CropImage(
                photo = CropPhoto.Loaded(rotatedBitmap),
                isSaving = true
            ),
            viewModel.screenState.value
        )
        viewModel.onImageCropped(croppedBitmap)
        advanceUntilIdle()

        verify(exactly = 1) { contentResolver.openOutputStream(croppedImageUri) }
    }

    @Test
    fun `when cleared before image is cropped then original is deleted and saved state is cleared`() = runTest {
        ViewModelStore().apply { put("key", viewModel) }.clear()
        advanceUntilIdle()

        assertEquals(listOf(imageUri), fakeFileSource.deletedUris)
        assertNull(savedStateHandle.get<Uri>("imageUri"))
    }

    @Test
    fun `when cleared after image is cropped then only the original is deleted`() = runTest {
        captureAndLoadPhoto()
        viewModel.onImageCropped(croppedBitmap)
        advanceUntilIdle()

        ViewModelStore().apply { put("key", viewModel) }.clear()
        advanceUntilIdle()

        assertEquals(listOf(imageUri), fakeFileSource.deletedUris)
    }

    @Test
    fun `when recreated after photo is captured then crop screen reloads the same photo`() = runTest {
        captureAndLoadPhoto()

        val recreatedViewModel = buildViewModel()

        assertEquals(
            CaptureAndCropImageScreenState.CropImage(photo = CropPhoto.Loading),
            recreatedViewModel.screenState.value
        )
        advanceUntilIdle()
        assertEquals(
            CaptureAndCropImageScreenState.CropImage(photo = CropPhoto.Loaded(rotatedBitmap)),
            recreatedViewModel.screenState.value
        )
        coVerify(exactly = 2) { getRotatedBitmapUseCase(imageUri) }
    }

    @Test
    fun `when recreated after retaking photo then state is capture image`() = runTest {
        captureAndLoadPhoto()
        viewModel.onRetakePhoto()

        val recreatedViewModel = buildViewModel()

        assertEquals(CaptureAndCropImageScreenState.CaptureImage(imageUri), recreatedViewModel.screenState.value)
    }
}
