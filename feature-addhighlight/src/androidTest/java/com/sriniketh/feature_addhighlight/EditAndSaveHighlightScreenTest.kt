package com.sriniketh.feature_addhighlight

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.sriniketh.core_design.ui.theme.AppTheme
import com.sriniketh.feature_addhighlight.fakes.FakeDateTimeSource
import com.sriniketh.feature_addhighlight.fakes.FakeFileSource
import com.sriniketh.feature_addhighlight.fakes.FakeHighlightsRepository
import com.sriniketh.feature_addhighlight.fakes.FakeTextAnalyzer
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class EditAndSaveHighlightScreenTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val capturedImageNavArg = "uri" to "content://test.jpg"
    private val highlightIdNavArg = "highlightId" to "highlight-id"

    private fun createViewModel(
        navArg: Pair<String, String>,
        textAnalyzer: FakeTextAnalyzer = FakeTextAnalyzer(),
        highlightsRepository: FakeHighlightsRepository = FakeHighlightsRepository()
    ): EditAndSaveHighlightViewModel = EditAndSaveHighlightViewModel(
        dateTimeSource = FakeDateTimeSource(),
        textAnalyzer = textAnalyzer,
        highlightsRepository = highlightsRepository,
        fileSource = FakeFileSource(),
        savedStateHandle = SavedStateHandle(mapOf(navArg)),
        ioDispatcher = Dispatchers.IO
    )

    @Test
    fun whenUIStateIsLoadingThenProgressIndicatorIsDisplayed() {
        val uiState = EditAndSaveHighlightUiState(isLoading = true)

        composeTestRule.setContent {
            AppTheme {
                EditAndSaveHighlight(
                    uiState = uiState,
                    updateHighlightText = {},
                    saveHighlight = {},
                    goBack = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("AddHighlightLoadingIndicator").assertIsDisplayed()
    }

    @Test
    fun whenUIStateIsLoadingThenSaveButtonClickIsIgnored() {
        val uiState = EditAndSaveHighlightUiState(isLoading = true, highlightText = "Some text")
        var saveHighlightCalled = false

        composeTestRule.setContent {
            AppTheme {
                EditAndSaveHighlight(
                    uiState = uiState,
                    updateHighlightText = {},
                    saveHighlight = { saveHighlightCalled = true },
                    goBack = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("SaveHighlightButton").performClick()
        assertFalse(saveHighlightCalled)
    }

    @Test
    fun whenUIStateIsNotLoadingThenProgressIndicatorIsNotDisplayed() {
        val uiState = EditAndSaveHighlightUiState(isLoading = false)

        composeTestRule.setContent {
            AppTheme {
                EditAndSaveHighlight(
                    uiState = uiState,
                    updateHighlightText = {},
                    saveHighlight = {},
                    goBack = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("AddHighlightLoadingIndicator").assertDoesNotExist()
    }

    @Test
    fun whenScreenIsDisplayedThenPageTitleShowsCorrectText() {
        val uiState = EditAndSaveHighlightUiState()

        composeTestRule.setContent {
            AppTheme {
                EditAndSaveHighlight(
                    uiState = uiState,
                    updateHighlightText = {},
                    saveHighlight = {},
                    goBack = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Save highlight").assertIsDisplayed()
    }

    @Test
    fun whenBackButtonIsClickedThenGoBackIsTriggered() {
        val uiState = EditAndSaveHighlightUiState()
        var goBackCalled = false

        composeTestRule.setContent {
            AppTheme {
                EditAndSaveHighlight(
                    uiState = uiState,
                    updateHighlightText = {},
                    saveHighlight = {},
                    goBack = { goBackCalled = true }
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithContentDescription("Go back").performClick()
        assertTrue(goBackCalled)
    }

    @Test
    fun whenHighlightTextIsProvidedThenTextFieldDisplaysText() {
        val testText = "This is a test highlight text"
        val uiState = EditAndSaveHighlightUiState(highlightText = testText)

        composeTestRule.setContent {
            AppTheme {
                EditAndSaveHighlight(
                    uiState = uiState,
                    updateHighlightText = {},
                    saveHighlight = {},
                    goBack = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText(testText).assertIsDisplayed()
    }

    @Test
    fun whenTextFieldIsChangedThenOnHighlightTextChangedIsCalled() {
        val uiState = EditAndSaveHighlightUiState()
        var changedText = ""

        composeTestRule.setContent {
            AppTheme {
                EditAndSaveHighlight(
                    uiState = uiState,
                    updateHighlightText = { changedText = it },
                    saveHighlight = {},
                    goBack = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        val newText = "Updated highlight text"
        composeTestRule.onNodeWithTag("AddHighlightTextField").performTextInput(newText)
        assertTrue(changedText.contains(newText))
    }

    @Test
    fun whenSaveButtonIsClickedThenOnSaveHighlightIsCalled() {
        val uiState = EditAndSaveHighlightUiState(highlightText = "Some text")
        var saveHighlightCalled = false

        composeTestRule.setContent {
            AppTheme {
                EditAndSaveHighlight(
                    uiState = uiState,
                    updateHighlightText = {},
                    saveHighlight = { saveHighlightCalled = true },
                    goBack = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("SaveHighlightButton").performClick()
        assertTrue(saveHighlightCalled)
    }

    @Test
    fun whenTextFieldIsDisplayedThenItAcceptsInput() {
        val uiState = EditAndSaveHighlightUiState(highlightText = "")

        composeTestRule.setContent {
            AppTheme {
                EditAndSaveHighlight(
                    uiState = uiState,
                    updateHighlightText = {},
                    saveHighlight = {},
                    goBack = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("AddHighlightTextField").assertIsDisplayed().assertIsEnabled()
    }

    @Test
    fun whenCaptureFlowScreenIsDisplayedThenProcessedHighlightTextIsShown() {
        val fakeTextAnalyzer = FakeTextAnalyzer().apply { textToReturn = "Recognized highlight text" }
        val viewModel = createViewModel(capturedImageNavArg, textAnalyzer = fakeTextAnalyzer)

        composeTestRule.setContent {
            AppTheme {
                EditAndSaveHighlightScreen(
                    viewModel = viewModel,
                    bookId = "book-id",
                    goBack = {}
                )
            }
        }

        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.onAllNodesWithText("Recognized highlight text").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithText("Recognized highlight text").assertIsDisplayed()
    }

    @Test
    fun whenCaptureFlowImageProcessingFailsThenErrorSnackbarIsShown() {
        val fakeTextAnalyzer = FakeTextAnalyzer().apply { shouldThrowException = true }
        val viewModel = createViewModel(capturedImageNavArg, textAnalyzer = fakeTextAnalyzer)

        composeTestRule.setContent {
            AppTheme {
                EditAndSaveHighlightScreen(
                    viewModel = viewModel,
                    bookId = "book-id",
                    goBack = {}
                )
            }
        }

        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.onAllNodesWithText("Error processing image for highlight text.")
                .fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun whenCaptureFlowSaveSucceedsThenHighlightIsStoredAndGoBackIsInvoked() {
        val fakeTextAnalyzer = FakeTextAnalyzer().apply { textToReturn = "Recognized highlight text" }
        val fakeHighlightsRepository = FakeHighlightsRepository()
        val viewModel = createViewModel(
            capturedImageNavArg,
            textAnalyzer = fakeTextAnalyzer,
            highlightsRepository = fakeHighlightsRepository
        )
        var goBackCalled = false

        composeTestRule.setContent {
            AppTheme {
                EditAndSaveHighlightScreen(
                    viewModel = viewModel,
                    bookId = "book-id",
                    goBack = { goBackCalled = true }
                )
            }
        }

        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.onAllNodesWithText("Recognized highlight text").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithTag("SaveHighlightButton").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) { goBackCalled }
        assertTrue(goBackCalled)
        val insertedHighlight = fakeHighlightsRepository.insertedHighlight
        assertEquals("book-id", insertedHighlight?.bookId)
        assertEquals("Recognized highlight text", insertedHighlight?.text)
    }

    @Test
    fun whenEditFlowScreenIsDisplayedThenLoadedHighlightTextAndTitleAreShown() {
        val viewModel = createViewModel(highlightIdNavArg)

        composeTestRule.setContent {
            AppTheme {
                EditAndSaveHighlightScreen(
                    viewModel = viewModel,
                    highlightId = "highlight-id",
                    bookId = "book-id",
                    goBack = {}
                )
            }
        }

        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.onAllNodesWithText("Test highlight text").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithText("Edit highlight").assertIsDisplayed()
    }

    @Test
    fun whenEditFlowLoadFailsThenErrorSnackbarIsShown() {
        val fakeHighlightsRepository = FakeHighlightsRepository().apply {
            shouldLoadHighlightFromDbThrowException = true
        }
        val viewModel = createViewModel(highlightIdNavArg, highlightsRepository = fakeHighlightsRepository)

        composeTestRule.setContent {
            AppTheme {
                EditAndSaveHighlightScreen(
                    viewModel = viewModel,
                    highlightId = "highlight-id",
                    bookId = "book-id",
                    goBack = {}
                )
            }
        }

        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.onAllNodesWithText("Error processing image for highlight text.")
                .fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun whenEditFlowUpdateFailsThenErrorSnackbarIsShown() {
        val fakeHighlightsRepository = FakeHighlightsRepository().apply {
            shouldInsertHighlightIntoDbThrowException = true
        }
        val viewModel = createViewModel(highlightIdNavArg, highlightsRepository = fakeHighlightsRepository)

        composeTestRule.setContent {
            AppTheme {
                EditAndSaveHighlightScreen(
                    viewModel = viewModel,
                    highlightId = "highlight-id",
                    bookId = "book-id",
                    goBack = {}
                )
            }
        }

        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.onAllNodesWithText("Test highlight text").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithTag("SaveHighlightButton").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.onAllNodesWithText("Error saving highlight.").fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun whenEditFlowUpdateSucceedsThenExistingHighlightIsUpdatedAndGoBackIsInvoked() {
        val fakeHighlightsRepository = FakeHighlightsRepository()
        val viewModel = createViewModel(highlightIdNavArg, highlightsRepository = fakeHighlightsRepository)
        var goBackCalled = false

        composeTestRule.setContent {
            AppTheme {
                EditAndSaveHighlightScreen(
                    viewModel = viewModel,
                    highlightId = "highlight-id",
                    bookId = "book-id",
                    goBack = { goBackCalled = true }
                )
            }
        }

        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.onAllNodesWithText("Test highlight text").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithTag("AddHighlightTextField").performTextReplacement("Edited text")
        composeTestRule.onNodeWithTag("SaveHighlightButton").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) { goBackCalled }
        assertTrue(goBackCalled)
        val insertedHighlight = fakeHighlightsRepository.insertedHighlight
        assertEquals("highlight-id", insertedHighlight?.id)
        assertEquals("book-id", insertedHighlight?.bookId)
        assertEquals("Edited text", insertedHighlight?.text)
    }
}
