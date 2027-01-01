package com.sriniketh.feature_viewhighlights

import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.core.app.ActivityOptionsCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.sriniketh.core_design.ui.theme.AppTheme
import kotlinx.collections.immutable.persistentListOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ViewHighlightsScreenTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun whenHighlightsListIsEmptyThenEmptyMessageIsDisplayed() {
        val uiState = ViewHighlightsUIState(highlights = persistentListOf())

        composeTestRule.setContent {
            AppTheme {
                ViewHighlights(
                    uiState = uiState,
                    bookId = "test-book-id",
                    onAction = {}
                )
            }
        }

        composeTestRule.onNodeWithText("No saved highlights").assertIsDisplayed()
    }

    @Test
    fun whenLoadFailsWithNoHighlightsThenErrorReplacesEmptyMessageAndRetryIsDispatched() {
        val actions = mutableListOf<ViewHighlightsAction>()

        composeTestRule.setContent {
            AppTheme {
                ViewHighlights(
                    uiState = ViewHighlightsUIState(errorMessage = R.string.gethighlights_error_message),
                    bookId = "test-book-id",
                    onAction = { actions.add(it) }
                )
            }
        }

        composeTestRule.onNodeWithText("Error retrieving saved highlights.").assertIsDisplayed()
        composeTestRule.onNodeWithText("No saved highlights").assertDoesNotExist()
        composeTestRule.onNodeWithTag("HighlightsRetryButton").performClick()
        assertEquals(listOf<ViewHighlightsAction>(ViewHighlightsAction.OnRetryLoadHighlights), actions)
    }

    @Test
    fun whenLoadFailsWithHighlightsShownThenErrorAndHighlightsAreDisplayed() {
        composeTestRule.setContent {
            AppTheme {
                ViewHighlights(
                    uiState = ViewHighlightsUIState(
                        errorMessage = R.string.gethighlights_error_message,
                        highlights = persistentListOf(createTestHighlightUIState(text = "Kept highlight"))
                    ),
                    bookId = "test-book-id",
                    onAction = {}
                )
            }
        }

        composeTestRule.onNodeWithText("Error retrieving saved highlights.").assertIsDisplayed()
        composeTestRule.onNodeWithTag("HighlightsRetryButton").assertIsDisplayed()
        composeTestRule.onNodeWithText("Kept highlight").assertIsDisplayed()
    }

    @Test
    fun whenHighlightsListIsNotEmptyThenEmptyMessageIsNotDisplayed() {
        val highlights = persistentListOf(createTestHighlightUIState())
        val uiState = ViewHighlightsUIState(highlights = highlights)

        composeTestRule.setContent {
            AppTheme {
                ViewHighlights(
                    uiState = uiState,
                    bookId = "test-book-id",
                    onAction = {}
                )
            }
        }

        composeTestRule.onNodeWithText("No saved highlights").assertDoesNotExist()
    }

    @Test
    fun whenHighlightsArePresentThenHighlightTextIsDisplayed() {
        val highlightText = "This is a test highlight"
        val highlights = persistentListOf(createTestHighlightUIState(text = highlightText))
        val uiState = ViewHighlightsUIState(highlights = highlights)

        composeTestRule.setContent {
            AppTheme {
                ViewHighlights(
                    uiState = uiState,
                    bookId = "test-book-id",
                    onAction = {}
                )
            }
        }

        composeTestRule.onNodeWithText(highlightText).assertIsDisplayed()
    }

    @Test
    fun whenHighlightsArePresentThenSavedTimestampIsDisplayed() {
        val savedOn = "2023-12-25"
        val highlights = persistentListOf(createTestHighlightUIState(savedOn = savedOn))
        val uiState = ViewHighlightsUIState(highlights = highlights)

        composeTestRule.setContent {
            AppTheme {
                ViewHighlights(
                    uiState = uiState,
                    bookId = "test-book-id",
                    onAction = {}
                )
            }
        }

        composeTestRule.onNodeWithText("Saved on: $savedOn").assertIsDisplayed()
    }

    @Test
    fun whenHighlightsArePresentThenMoreOptionsButtonIsDisplayed() {
        val highlights = persistentListOf(createTestHighlightUIState())
        val uiState = ViewHighlightsUIState(highlights = highlights)

        composeTestRule.setContent {
            AppTheme {
                ViewHighlights(
                    uiState = uiState,
                    bookId = "test-book-id",
                    onAction = {}
                )
            }
        }

        composeTestRule.onNodeWithContentDescription("Options Menu").assertIsDisplayed()
    }

    @Test
    fun whenPageTitleIsDisplayedThenShowsCorrectText() {
        val uiState = ViewHighlightsUIState()

        composeTestRule.setContent {
            AppTheme {
                ViewHighlights(
                    uiState = uiState,
                    bookId = "test-book-id",
                    onAction = {}
                )
            }
        }

        composeTestRule.onNodeWithText("Saved highlights").assertIsDisplayed()
    }

    @Test
    fun whenFloatingActionButtonIsDisplayedThenShowsAddIcon() {
        val uiState = ViewHighlightsUIState()

        composeTestRule.setContent {
            AppTheme {
                ViewHighlights(
                    uiState = uiState,
                    bookId = "test-book-id",
                    onAction = {}
                )
            }
        }

        composeTestRule.onNodeWithContentDescription("Add highlight").assertIsDisplayed()
    }

    @Test
    fun whenBackButtonIsClickedThenOnBackPressedEventIsTriggered() {
        val uiState = ViewHighlightsUIState()
        var actionTriggered: ViewHighlightsAction? = null

        composeTestRule.setContent {
            AppTheme {
                ViewHighlights(
                    uiState = uiState,
                    bookId = "test-book-id",
                    onAction = { actionTriggered = it }
                )
            }
        }

        composeTestRule.onNodeWithContentDescription("Go back").performClick()
        assertEquals(ViewHighlightsAction.OnBackPressed, actionTriggered)
    }

    @Test
    fun whenMoreOptionsIsClickedThenDropdownMenuIsDisplayed() {
        val highlights = persistentListOf(createTestHighlightUIState())
        val uiState = ViewHighlightsUIState(highlights = highlights)

        composeTestRule.setContent {
            AppTheme {
                ViewHighlights(
                    uiState = uiState,
                    bookId = "test-book-id",
                    onAction = {}
                )
            }
        }

        composeTestRule.onNodeWithContentDescription("Options Menu").performClick()
        composeTestRule.onNodeWithText("Copy").assertIsDisplayed()
        composeTestRule.onNodeWithText("Edit").assertIsDisplayed()
        composeTestRule.onNodeWithText("Delete").assertIsDisplayed()
    }

    @Test
    fun whenEditMenuItemIsClickedThenOnEditHighlightEventIsTriggered() {
        val highlightId = "test-highlight-id"
        val highlights = persistentListOf(createTestHighlightUIState(id = highlightId))
        val uiState = ViewHighlightsUIState(highlights = highlights)
        var actionTriggered: ViewHighlightsAction? = null

        composeTestRule.setContent {
            AppTheme {
                ViewHighlights(
                    uiState = uiState,
                    bookId = "test-book-id",
                    onAction = { actionTriggered = it }
                )
            }
        }

        composeTestRule.onNodeWithContentDescription("Options Menu").performClick()
        composeTestRule.onNodeWithTag("HighlightMenuItemEdit").performClick()
        assertTrue(actionTriggered is ViewHighlightsAction.OnEditHighlight)
        assertEquals(highlightId, (actionTriggered as ViewHighlightsAction.OnEditHighlight).highlightId)
    }

    @Test
    fun whenDeleteMenuItemIsClickedThenDeleteDialogIsDisplayed() {
        val highlights = persistentListOf(createTestHighlightUIState())
        val uiState = ViewHighlightsUIState(highlights = highlights)

        composeTestRule.setContent {
            AppTheme {
                ViewHighlights(
                    uiState = uiState,
                    bookId = "test-book-id",
                    onAction = {}
                )
            }
        }

        composeTestRule.onNodeWithContentDescription("Options Menu").performClick()
        composeTestRule.onNodeWithTag("HighlightMenuItemDelete").performClick()
        composeTestRule.onNodeWithText("Delete highlight").assertIsDisplayed()
        composeTestRule.onNodeWithText(
            "Are you sure you want to remove this highlight from your device?"
        ).assertIsDisplayed()
    }

    @Test
    fun whenDeleteDialogConfirmIsClickedThenOnDeleteIsCalled() {
        val highlightId = "test-id"
        val uiState = ViewHighlightsUIState(highlights = persistentListOf(createTestHighlightUIState(id = highlightId)))
        var actionTriggered: ViewHighlightsAction? = null

        composeTestRule.setContent {
            AppTheme {
                ViewHighlights(
                    uiState = uiState,
                    bookId = "test-book-id",
                    onAction = { actionTriggered = it }
                )
            }
        }

        composeTestRule.onNodeWithContentDescription("Options Menu").performClick()
        composeTestRule.onNodeWithTag("HighlightMenuItemDelete").performClick()
        composeTestRule.onNodeWithTag("DeleteHighlightConfirmButton").performClick()
        assertTrue(actionTriggered is ViewHighlightsAction.OnDeleteHighlight)
        assertEquals(highlightId, (actionTriggered as ViewHighlightsAction.OnDeleteHighlight).highlightId)
    }

    @Test
    fun whenDeleteDialogCancelIsClickedThenDialogIsDismissed() {
        val highlights = persistentListOf(createTestHighlightUIState())
        val uiState = ViewHighlightsUIState(highlights = highlights)

        composeTestRule.setContent {
            AppTheme {
                ViewHighlights(
                    uiState = uiState,
                    bookId = "test-book-id",
                    onAction = {}
                )
            }
        }

        composeTestRule.onNodeWithContentDescription("Options Menu").performClick()
        composeTestRule.onNodeWithTag("HighlightMenuItemDelete").performClick()
        composeTestRule.onNodeWithTag("DeleteHighlightCancelButton").performClick()
        composeTestRule.onNodeWithText("Delete highlight").assertDoesNotExist()
    }

    @Test
    fun whenHighlightTextIsEditedThenNewTextIsDisplayedImmediately() {
        val highlightId = "test-id"
        var uiState by mutableStateOf(
            ViewHighlightsUIState(
                highlights = persistentListOf(
                    createTestHighlightUIState(id = highlightId, text = "Original highlight text")
                )
            )
        )

        composeTestRule.setContent {
            AppTheme {
                ViewHighlights(
                    uiState = uiState,
                    bookId = "test-book-id",
                    onAction = {}
                )
            }
        }

        composeTestRule.onNodeWithText("Original highlight text").assertIsDisplayed()

        uiState = ViewHighlightsUIState(
            highlights = persistentListOf(
                createTestHighlightUIState(id = highlightId, text = "Edited highlight text")
            )
        )

        composeTestRule.onNodeWithText("Edited highlight text").assertIsDisplayed()
        composeTestRule.onNodeWithText("Original highlight text").assertDoesNotExist()
    }

    @Test
    fun whenShareButtonIsClickedThenOnExportHighlightsEventIsTriggered() {
        val bookId = "test-book-id"
        val uiState = ViewHighlightsUIState()
        var actionTriggered: ViewHighlightsAction? = null

        composeTestRule.setContent {
            AppTheme {
                ViewHighlights(
                    uiState = uiState,
                    bookId = bookId,
                    onAction = { actionTriggered = it }
                )
            }
        }

        composeTestRule.onNodeWithContentDescription("Share highlights").performClick()
        assertTrue(actionTriggered is ViewHighlightsAction.OnExportHighlights)
        assertEquals(bookId, (actionTriggered as ViewHighlightsAction.OnExportHighlights).bookId)
    }

    @Test
    fun whenCopyMenuItemIsClickedThenDropdownMenuIsDismissed() {
        val highlights = persistentListOf(createTestHighlightUIState())
        val uiState = ViewHighlightsUIState(highlights = highlights)

        composeTestRule.setContent {
            AppTheme {
                ViewHighlights(
                    uiState = uiState,
                    bookId = "test-book-id",
                    onAction = {}
                )
            }
        }

        composeTestRule.onNodeWithContentDescription("Options Menu").performClick()
        composeTestRule.onNodeWithTag("HighlightMenuItemCopy").performClick()

        composeTestRule.onNodeWithText("Copy").assertDoesNotExist()
    }

    @Test
    fun whenHighlightTextExceedsLimitThenTruncatedTextIsDisplayedWithEllipsis() {
        val longText = "A".repeat(300)
        val truncatedText = "A".repeat(250) + " ..."
        val highlights = persistentListOf(createTestHighlightUIState(text = longText))
        val uiState = ViewHighlightsUIState(highlights = highlights)

        composeTestRule.setContent {
            AppTheme {
                ViewHighlights(
                    uiState = uiState,
                    bookId = "test-book-id",
                    onAction = {}
                )
            }
        }

        composeTestRule.onNodeWithText(truncatedText).assertIsDisplayed()
        composeTestRule.onNodeWithText(longText).assertDoesNotExist()
    }

    @Test
    fun whenTruncatedHighlightIsClickedThenFullTextIsDisplayed() {
        val longText = "B".repeat(300)
        val truncatedText = "B".repeat(250) + " ..."
        val highlights = persistentListOf(createTestHighlightUIState(text = longText))
        val uiState = ViewHighlightsUIState(highlights = highlights)

        composeTestRule.setContent {
            AppTheme {
                ViewHighlights(
                    uiState = uiState,
                    bookId = "test-book-id",
                    onAction = {}
                )
            }
        }

        composeTestRule.onNodeWithText(truncatedText).performClick()

        composeTestRule.onNodeWithText(longText).assertIsDisplayed()
        composeTestRule.onNodeWithText(truncatedText).assertDoesNotExist()
    }

    @Test
    fun whenScrolledPastSecondItemThenFloatingActionButtonIsHidden() {
        val highlights = persistentListOf(
            *Array(20) { index ->
                createTestHighlightUIState(id = "id-$index", text = "Highlight $index")
            }
        )
        val uiState = ViewHighlightsUIState(highlights = highlights)

        composeTestRule.setContent {
            AppTheme {
                ViewHighlights(
                    uiState = uiState,
                    bookId = "test-book-id",
                    onAction = {}
                )
            }
        }

        composeTestRule.onNodeWithContentDescription("Add highlight").assertIsDisplayed()

        composeTestRule.onNodeWithTag("HighlightsList").performScrollToIndex(15)

        composeTestRule.onNodeWithContentDescription("Add highlight").assertDoesNotExist()
    }

    @Test
    fun whenCameraPermissionNeverRequestedThenFabClickRequestsPermission() {
        val cameraPermission = FakeCameraPermission(onRequest = { isGranted = true })
        val actions = setCameraPermissionContent(cameraPermission)

        clickAddHighlight()

        assertNoCameraPermissionDialog()
        assertEquals(1, cameraPermission.requestCount)
        assertEquals(listOf(ViewHighlightsAction.OnCameraPermissionGranted), actions)
    }

    @Test
    fun whenCameraPermissionGrantedThenSecondFabClickNavigatesWithoutDialogOrRequest() {
        val cameraPermission = FakeCameraPermission(onRequest = { isGranted = true })
        val actions = setCameraPermissionContent(cameraPermission)

        clickAddHighlight()
        clickAddHighlight()

        assertNoCameraPermissionDialog()
        assertEquals(1, cameraPermission.requestCount)
        assertEquals(
            listOf(
                ViewHighlightsAction.OnCameraPermissionGranted,
                ViewHighlightsAction.OnCameraPermissionGranted
            ),
            actions
        )
    }

    @Test
    fun whenCameraPermissionDeniedOnceThenFabClickShowsRationaleDialog() {
        val cameraPermission = FakeCameraPermission(onRequest = { shouldShowRationale = true })
        val actions = setCameraPermissionContent(cameraPermission)

        clickAddHighlight()
        clickAddHighlight()

        composeTestRule.onNodeWithText("Camera access needed").assertIsDisplayed()
        assertEquals(1, cameraPermission.requestCount)
        assertEquals(listOf(ViewHighlightsAction.OnCameraPermissionDenied), actions)
    }

    @Test
    fun whenSystemPromptIsDismissedThenNextFabClickRequestsPermissionAgain() {
        val cameraPermission = FakeCameraPermission()
        val actions = setCameraPermissionContent(cameraPermission)

        clickAddHighlight()
        clickAddHighlight()

        assertNoCameraPermissionDialog()
        assertEquals(2, cameraPermission.requestCount)
        assertEquals(
            listOf(
                ViewHighlightsAction.OnCameraPermissionDenied,
                ViewHighlightsAction.OnCameraPermissionDenied
            ),
            actions
        )
    }

    @Test
    fun whenSystemPromptIsDismissedAfterRationaleThenNextFabClickShowsRationaleDialog() {
        val cameraPermission = FakeCameraPermission(shouldShowRationale = true)
        setCameraPermissionContent(cameraPermission)

        clickAddHighlight()
        composeTestRule.onNodeWithTag("CameraPermissionRationaleConfirmButton").performClick()
        clickAddHighlight()

        composeTestRule.onNodeWithText("Camera access needed").assertIsDisplayed()
        composeTestRule.onNodeWithText("Camera access denied").assertDoesNotExist()
    }

    @Test
    fun whenRationaleDialogConfirmedThenDialogDismissesAndPermissionIsRequestedAgain() {
        val cameraPermission = FakeCameraPermission(shouldShowRationale = true, onRequest = { isGranted = true })
        val actions = setCameraPermissionContent(cameraPermission)

        clickAddHighlight()
        composeTestRule.onNodeWithTag("CameraPermissionRationaleConfirmButton").performClick()

        assertNoCameraPermissionDialog()
        assertEquals(1, cameraPermission.requestCount)
        assertEquals(listOf(ViewHighlightsAction.OnCameraPermissionGranted), actions)
    }

    @Test
    fun whenRationaleDialogCancelledThenDialogDismissesWithoutRequestingPermission() {
        val cameraPermission = FakeCameraPermission(shouldShowRationale = true)
        val actions = setCameraPermissionContent(cameraPermission)

        clickAddHighlight()
        composeTestRule.onNodeWithTag("CameraPermissionRationaleCancelButton").performClick()

        assertNoCameraPermissionDialog()
        assertEquals(0, cameraPermission.requestCount)
        assertTrue(actions.isEmpty())
    }

    @Test
    fun whenCameraPermissionPermanentlyDeniedThenFabClickShowsSettingsDialog() {
        val cameraPermission = permanentlyDenyingCameraPermission()
        setCameraPermissionContent(cameraPermission)

        denyPermanentlyAndClickAddHighlight()

        composeTestRule.onNodeWithText("Camera access denied").assertIsDisplayed()
        assertEquals(1, cameraPermission.requestCount)
    }

    @Test
    fun whenPermanentDenialSurvivesStateRestorationThenFabClickShowsSettingsDialog() {
        val restorationTester = StateRestorationTester(composeTestRule)
        val cameraPermission = permanentlyDenyingCameraPermission()
        restorationTester.setContent {
            CameraPermissionContent(cameraPermission = cameraPermission, onAction = {})
        }
        clickAddHighlight()
        composeTestRule.onNodeWithTag("CameraPermissionRationaleConfirmButton").performClick()

        restorationTester.emulateSavedInstanceStateRestore()
        clickAddHighlight()

        composeTestRule.onNodeWithText("Camera access denied").assertIsDisplayed()
    }

    @Test
    fun whenPermissionIsGrantedInSettingsThenFabClickNavigatesWithoutDialog() {
        val cameraPermission = permanentlyDenyingCameraPermission()
        val actions = setCameraPermissionContent(cameraPermission)
        denyPermanentlyAndClickAddHighlight()
        composeTestRule.onNodeWithTag("CameraPermissionSettingsConfirmButton").performClick()

        cameraPermission.isGranted = true
        clickAddHighlight()

        assertNoCameraPermissionDialog()
        assertEquals(1, cameraPermission.requestCount)
        assertEquals(ViewHighlightsAction.OnCameraPermissionGranted, actions.last())
    }

    @Test
    fun whenReturningFromSettingsWithoutGrantThenFabClickRequestsPermissionAgain() {
        val cameraPermission = permanentlyDenyingCameraPermission()
        setCameraPermissionContent(cameraPermission)
        denyPermanentlyAndClickAddHighlight()
        composeTestRule.onNodeWithTag("CameraPermissionSettingsConfirmButton").performClick()

        clickAddHighlight()

        assertNoCameraPermissionDialog()
        assertEquals(2, cameraPermission.requestCount)
    }

    @Test
    fun whenSettingsDialogConfirmedThenOnOpenAppSettingsIsCalled() {
        var settingsOpened = false
        setCameraPermissionContent(
            cameraPermission = permanentlyDenyingCameraPermission(),
            onOpenAppSettings = { settingsOpened = true }
        )

        denyPermanentlyAndClickAddHighlight()
        composeTestRule.onNodeWithTag("CameraPermissionSettingsConfirmButton").performClick()

        composeTestRule.onNodeWithText("Camera access denied").assertDoesNotExist()
        assertTrue(settingsOpened)
    }

    @Test
    fun whenSettingsDialogCancelledThenDialogDismissesWithoutOpeningSettings() {
        var settingsOpened = false
        setCameraPermissionContent(
            cameraPermission = permanentlyDenyingCameraPermission(),
            onOpenAppSettings = { settingsOpened = true }
        )

        denyPermanentlyAndClickAddHighlight()
        composeTestRule.onNodeWithTag("CameraPermissionSettingsCancelButton").performClick()

        composeTestRule.onNodeWithText("Camera access denied").assertDoesNotExist()
        assertFalse(settingsOpened)
    }

    private fun setCameraPermissionContent(
        cameraPermission: FakeCameraPermission,
        onOpenAppSettings: () -> Unit = {}
    ): List<ViewHighlightsAction> {
        val actions = mutableListOf<ViewHighlightsAction>()
        composeTestRule.setContent {
            CameraPermissionContent(
                cameraPermission = cameraPermission,
                onOpenAppSettings = onOpenAppSettings,
                onAction = { actions += it }
            )
        }
        return actions
    }

    @Composable
    private fun CameraPermissionContent(
        cameraPermission: FakeCameraPermission,
        onAction: (ViewHighlightsAction) -> Unit,
        onOpenAppSettings: () -> Unit = {}
    ) {
        CompositionLocalProvider(LocalActivityResultRegistryOwner provides cameraPermission) {
            AppTheme {
                ViewHighlights(
                    uiState = ViewHighlightsUIState(),
                    bookId = "test-book-id",
                    isCameraPermissionGranted = { cameraPermission.isGranted },
                    shouldShowCameraPermissionRationale = { cameraPermission.shouldShowRationale },
                    onOpenAppSettings = onOpenAppSettings,
                    onAction = onAction
                )
            }
        }
    }

    private fun clickAddHighlight() {
        composeTestRule.onNodeWithContentDescription("Add highlight").performClick()
    }

    private fun denyPermanentlyAndClickAddHighlight() {
        clickAddHighlight()
        composeTestRule.onNodeWithTag("CameraPermissionRationaleConfirmButton").performClick()
        clickAddHighlight()
    }

    private fun assertNoCameraPermissionDialog() {
        composeTestRule.onNodeWithText("Camera access needed").assertDoesNotExist()
        composeTestRule.onNodeWithText("Camera access denied").assertDoesNotExist()
    }

    private fun permanentlyDenyingCameraPermission() = FakeCameraPermission(
        shouldShowRationale = true,
        onRequest = { shouldShowRationale = false }
    )

    private fun createTestHighlightUIState(
        id: String = "test-id",
        text: String = "test text",
        savedOn: String = "2023-01-01"
    ) = HighlightUIState(
        id = id,
        text = text,
        savedOn = savedOn
    )
}

private class FakeCameraPermission(
    var isGranted: Boolean = false,
    var shouldShowRationale: Boolean = false,
    private val onRequest: FakeCameraPermission.() -> Unit = {}
) : ActivityResultRegistryOwner {
    var requestCount = 0
        private set

    override val activityResultRegistry = object : ActivityResultRegistry() {
        override fun <I, O> onLaunch(
            requestCode: Int,
            contract: ActivityResultContract<I, O>,
            input: I,
            options: ActivityOptionsCompat?
        ) {
            requestCount++
            onRequest()
            dispatchResult(requestCode, isGranted)
        }
    }
}
