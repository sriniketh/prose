package com.sriniketh.feature_viewhighlights

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResult
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.core.app.ActivityOptionsCompat
import androidx.core.content.IntentCompat
import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.sriniketh.core_data.usecases.ExportHighlightsUseCase
import com.sriniketh.core_data.usecases.FormatHighlightTimestampUseCase
import com.sriniketh.core_design.ui.theme.AppTheme
import com.sriniketh.feature_viewhighlights.fakes.FakeBooksRepository
import com.sriniketh.feature_viewhighlights.fakes.FakeFileSource
import com.sriniketh.feature_viewhighlights.fakes.FakeHighlightsRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ViewHighlightsScreenEffectsTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val highlightsRepository = FakeHighlightsRepository()
    private val booksRepository = FakeBooksRepository()
    private val fileSource = FakeFileSource()
    private val activityResults = FakeActivityResultRegistryOwner()
    private val startedIntents = mutableListOf<Intent>()
    private val editedHighlightIds = mutableListOf<String>()
    private var goBackCount = 0
    private var goToAddHighlightCount = 0

    @Test
    fun whenDeleteIsConfirmedThenHighlightIsDeletedFromRepository() {
        setScreen()

        deleteHighlight()

        composeTestRule.waitForIdle()
        assertEquals(listOf(highlightsRepository.fakeHighlight.id), highlightsRepository.deletedHighlightIds)
        composeTestRule.onNodeWithText("Unable to delete highlight.").assertDoesNotExist()
    }

    @Test
    fun whenDeleteFailsThenErrorSnackbarIsShown() {
        highlightsRepository.shouldDeleteFail = true
        setScreen()

        deleteHighlight()

        composeTestRule.onNodeWithText("Unable to delete highlight.").assertIsDisplayed()
    }

    @Test
    fun whenExportSucceedsThenShareSheetIsLaunchedWithReadableJsonFile() {
        setScreen()

        composeTestRule.onNodeWithContentDescription("Share highlights").performClick()
        composeTestRule.waitForIdle()

        val chooser = activityResults.launchedIntents.single()
        val shareIntent = checkNotNull(
            IntentCompat.getParcelableExtra(chooser, Intent.EXTRA_INTENT, Intent::class.java)
        )
        assertEquals(Intent.ACTION_CHOOSER, chooser.action)
        assertEquals(Intent.ACTION_SEND, shareIntent.action)
        assertEquals("application/json", shareIntent.type)
        assertEquals(
            fileSource.exportedFileUri,
            IntentCompat.getParcelableExtra(shareIntent, Intent.EXTRA_STREAM, Uri::class.java)
        )
        assertTrue(shareIntent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
    }

    @Test
    fun whenExportFailsThenErrorSnackbarIsShownWithoutSharing() {
        booksRepository.shouldGetBookFail = true
        setScreen()

        composeTestRule.onNodeWithContentDescription("Share highlights").performClick()

        composeTestRule.onNodeWithText("Unable to export highlights.").assertIsDisplayed()
        assertTrue(activityResults.launchedIntents.isEmpty())
    }

    @Test
    fun whenCameraPermissionIsDeniedThenSnackbarActionOpensAppSettings() {
        setScreen(isCameraPermissionGranted = false)

        composeTestRule.onNodeWithContentDescription("Add highlight").performClick()
        composeTestRule.onNodeWithText("Please allow access to take picture to scan text for highlights.")
            .assertIsDisplayed()
        composeTestRule.onNodeWithText("Open settings").performClick()
        composeTestRule.waitForIdle()

        val settingsIntent = startedIntents.single()
        assertEquals(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, settingsIntent.action)
        assertEquals("package", settingsIntent.data?.scheme)
        assertEquals(listOf(Manifest.permission.CAMERA), activityResults.requestedPermissions)
        assertEquals(0, goToAddHighlightCount)
    }

    @Test
    fun whenCameraPermissionIsGrantedThenAddHighlightNavigatesWithoutRequesting() {
        setScreen(isCameraPermissionGranted = true)

        composeTestRule.onNodeWithContentDescription("Add highlight").performClick()

        assertEquals(1, goToAddHighlightCount)
        assertTrue(activityResults.requestedPermissions.isEmpty())
    }

    @Test
    fun whenEditIsClickedThenGoToEditHighlightIsCalledWithHighlightId() {
        setScreen()

        composeTestRule.onNodeWithContentDescription("Options Menu").performClick()
        composeTestRule.onNodeWithTag("HighlightMenuItemEdit").performClick()

        assertEquals(listOf(highlightsRepository.fakeHighlight.id), editedHighlightIds)
    }

    @Test
    fun whenBackIsClickedThenGoBackIsCalled() {
        setScreen()

        composeTestRule.onNodeWithContentDescription("Go back").performClick()

        assertEquals(1, goBackCount)
    }

    private fun deleteHighlight() {
        composeTestRule.onNodeWithContentDescription("Options Menu").performClick()
        composeTestRule.onNodeWithTag("HighlightMenuItemDelete").performClick()
        composeTestRule.onNodeWithTag("DeleteHighlightConfirmButton").performClick()
    }

    private fun setScreen(isCameraPermissionGranted: Boolean = false) {
        val viewModel = createViewModel()
        composeTestRule.setContent {
            val baseContext = LocalContext.current
            val context = remember(baseContext) {
                FakePermissionContext(baseContext, isCameraPermissionGranted, startedIntents)
            }
            CompositionLocalProvider(
                LocalContext provides context,
                LocalActivityResultRegistryOwner provides activityResults
            ) {
                AppTheme {
                    ViewHighlightsScreen(
                        viewModel = viewModel,
                        bookId = "test-book-id",
                        goBack = { goBackCount++ },
                        goToAddHighlightScreen = { goToAddHighlightCount++ },
                        goToEditHighlightScreen = { editedHighlightIds.add(it) }
                    )
                }
            }
        }
        composeTestRule.onNodeWithText(highlightsRepository.fakeHighlight.text).assertIsDisplayed()
    }

    private fun createViewModel(): ViewHighlightsViewModel {
        val formatHighlightTimestampUseCase = FormatHighlightTimestampUseCase()
        return ViewHighlightsViewModel(
            highlightsRepository = highlightsRepository,
            exportHighlightsUseCase = ExportHighlightsUseCase(
                booksRepository,
                highlightsRepository,
                fileSource,
                formatHighlightTimestampUseCase
            ),
            formatHighlightTimestampUseCase = formatHighlightTimestampUseCase,
            savedStateHandle = SavedStateHandle(mapOf("bookId" to "test-book-id"))
        )
    }
}

private class FakePermissionContext(
    base: Context,
    private val isCameraPermissionGranted: Boolean,
    private val startedIntents: MutableList<Intent>
) : ContextWrapper(base) {

    override fun checkPermission(permission: String, pid: Int, uid: Int): Int = when {
        permission != Manifest.permission.CAMERA -> super.checkPermission(permission, pid, uid)
        isCameraPermissionGranted -> PackageManager.PERMISSION_GRANTED
        else -> PackageManager.PERMISSION_DENIED
    }

    override fun startActivity(intent: Intent) {
        startedIntents.add(intent)
    }
}

private class FakeActivityResultRegistryOwner : ActivityResultRegistryOwner {

    val launchedIntents = mutableListOf<Intent>()
    val requestedPermissions = mutableListOf<String>()

    override val activityResultRegistry = object : ActivityResultRegistry() {
        override fun <I, O> onLaunch(
            requestCode: Int,
            contract: ActivityResultContract<I, O>,
            input: I,
            options: ActivityOptionsCompat?
        ) {
            when (contract) {
                is ActivityResultContracts.RequestPermission -> {
                    requestedPermissions.add(input as String)
                    dispatchResult(requestCode, false)
                }

                is ActivityResultContracts.StartActivityForResult -> {
                    launchedIntents.add(input as Intent)
                    dispatchResult(requestCode, ActivityResult(Activity.RESULT_CANCELED, null))
                }
            }
        }
    }
}
