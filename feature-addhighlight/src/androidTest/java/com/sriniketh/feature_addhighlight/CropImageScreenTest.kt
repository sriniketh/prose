package com.sriniketh.feature_addhighlight

import android.graphics.Bitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.sriniketh.core_design.ui.theme.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CropImageScreenTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val loadedPhoto = CropPhoto.Loaded(Bitmap.createBitmap(200, 200, Bitmap.Config.ARGB_8888))
    private val croppedBitmaps = mutableListOf<Bitmap>()
    private var retakePhotoCount = 0

    private fun setCropImageScreen(photo: CropPhoto, isSaving: Boolean = false) {
        composeTestRule.setContent {
            AppTheme {
                CropImageScreen(
                    photo = photo,
                    isSaving = isSaving,
                    onImageCropped = { croppedBitmaps.add(it) },
                    onRetakePhoto = { retakePhotoCount++ }
                )
            }
        }
    }

    @Test
    fun whenPhotoIsLoadingThenLoadingIndicatorIsShownAndCropFabIsDisabled() {
        setCropImageScreen(CropPhoto.Loading)

        composeTestRule.onNodeWithTag("AddHighlightCropImageScreen").assertIsDisplayed()
        composeTestRule.onNodeWithTag("CropImageLoadingIndicator").assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription("Done cropping button").assertIsNotEnabled()
    }

    @Test
    fun whenPhotoIsLoadedThenClickingCropFabCropsImage() {
        setCropImageScreen(loadedPhoto)

        composeTestRule.onNodeWithTag("CropImageLoadingIndicator").assertDoesNotExist()
        composeTestRule.onNodeWithContentDescription("Done cropping button")
            .assertIsDisplayed()
            .assertIsEnabled()
            .performClick()

        composeTestRule.waitUntil { croppedBitmaps.isNotEmpty() }
        assertEquals(1, croppedBitmaps.size)
    }

    @Test
    fun whenCroppedImageIsSavingThenClickingCropFabDoesNothing() {
        setCropImageScreen(loadedPhoto, isSaving = true)

        composeTestRule.onNodeWithTag("CropImageLoadingIndicator").assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription("Done cropping button")
            .assertIsNotEnabled()
            .performClick()

        composeTestRule.waitForIdle()
        assertTrue(croppedBitmaps.isEmpty())
    }

    @Test
    fun whenPhotoFailsToLoadThenRetakePhotoIsOffered() {
        setCropImageScreen(CropPhoto.LoadFailed)

        composeTestRule.onNodeWithText("Error loading photo.").assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription("Done cropping button").assertIsNotEnabled()
        composeTestRule.onNodeWithText("Retake photo").performClick()

        assertEquals(1, retakePhotoCount)
    }
}
