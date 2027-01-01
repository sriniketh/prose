package com.sriniketh.feature_viewhighlights

import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.test
import com.sriniketh.core_data.usecases.ExportHighlightsUseCase
import com.sriniketh.core_data.usecases.FormatHighlightTimestampUseCase
import com.sriniketh.core_models.book.Highlight
import com.sriniketh.feature_viewhighlights.fakes.FakeBooksRepository
import com.sriniketh.feature_viewhighlights.fakes.FakeFileSource
import com.sriniketh.feature_viewhighlights.fakes.FakeHighlightsRepository
import java.time.ZoneId
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ViewHighlightsViewModelTest {

    private lateinit var fakeHighlightsRepository: FakeHighlightsRepository
    private lateinit var fakeBooksRepository: FakeBooksRepository
    private lateinit var fakeFileSource: FakeFileSource
    private lateinit var exportHighlightsUseCase: ExportHighlightsUseCase
    private lateinit var formatHighlightTimestampUseCase: FormatHighlightTimestampUseCase
    private lateinit var originalLocale: Locale

    @Before
    fun setup() {
        originalLocale = Locale.getDefault()
        Locale.setDefault(Locale.US)
        Dispatchers.setMain(StandardTestDispatcher())
        fakeHighlightsRepository = FakeHighlightsRepository()
        fakeBooksRepository = FakeBooksRepository()
        fakeFileSource = FakeFileSource()
        formatHighlightTimestampUseCase = FormatHighlightTimestampUseCase()
        exportHighlightsUseCase = ExportHighlightsUseCase(
            fakeBooksRepository,
            fakeHighlightsRepository,
            fakeFileSource,
            formatHighlightTimestampUseCase
        )
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
        Locale.setDefault(originalLocale)
    }

    private fun buildViewModel() = ViewHighlightsViewModel(
        fakeHighlightsRepository,
        exportHighlightsUseCase,
        formatHighlightTimestampUseCase,
        SavedStateHandle(mapOf("bookId" to "test-book-id"))
    )

    @Test
    fun `when created then highlights are collected once for the book id in saved state`() = runTest {
        val viewModel = buildViewModel()
        assertTrue(viewModel.highlightsUIStateFlow.value.isLoading)
        advanceUntilIdle()

        val state = viewModel.highlightsUIStateFlow.value
        assertFalse(state.isLoading)
        assertEquals(listOf("test-highlight-id"), state.highlights.map { it.id })
        assertEquals(listOf("test-book-id"), fakeHighlightsRepository.bookIdsCollected)
    }

    @Test
    fun `when getHighlights fails after loading then highlights already shown are kept`() = runTest {
        fakeHighlightsRepository.shouldFailAfterEmittingHighlights = true

        val viewModel = buildViewModel()
        advanceUntilIdle()

        val state = viewModel.highlightsUIStateFlow.value
        assertFalse(state.isLoading)
        assertEquals(R.string.gethighlights_error_message, state.errorMessage)
        assertEquals(listOf("test-highlight-id"), state.highlights.map { it.id })
    }

    @Test
    fun `when getHighlights fails then shows error message`() = runTest {
        fakeHighlightsRepository.shouldGetAllHighlightsForBookFromDbThrowException = true

        val viewModel = buildViewModel()
        advanceUntilIdle()

        val state = viewModel.highlightsUIStateFlow.value
        assertFalse(state.isLoading)
        assertEquals(R.string.gethighlights_error_message, state.errorMessage)
    }

    @Test
    fun `when load is retried after a failure then error is cleared and highlights are collected again`() = runTest {
        fakeHighlightsRepository.shouldGetAllHighlightsForBookFromDbThrowException = true
        val viewModel = buildViewModel()
        advanceUntilIdle()
        fakeHighlightsRepository.shouldGetAllHighlightsForBookFromDbThrowException = false

        viewModel.highlightsUIStateFlow.test {
            awaitItem()

            viewModel.processAction(ViewHighlightsAction.OnRetryLoadHighlights)

            val loadingState = awaitItem()
            assertTrue(loadingState.isLoading)
            assertNull(loadingState.errorMessage)
            val loadedState = awaitItem()
            assertFalse(loadedState.isLoading)
            assertNull(loadedState.errorMessage)
            assertEquals(listOf("test-highlight-id"), loadedState.highlights.map { it.id })
        }
        assertEquals(listOf("test-book-id", "test-book-id"), fakeHighlightsRepository.bookIdsCollected)
    }

    @Test
    fun `when delete succeeds after a failed load then loading is cleared and error is kept`() = runTest {
        fakeHighlightsRepository.shouldFailAfterEmittingHighlights = true
        val viewModel = buildViewModel()
        advanceUntilIdle()

        viewModel.processAction(ViewHighlightsAction.OnDeleteHighlight("test-highlight-id"))
        advanceUntilIdle()

        val state = viewModel.highlightsUIStateFlow.value
        assertFalse(state.isLoading)
        assertEquals(R.string.gethighlights_error_message, state.errorMessage)
    }

    @Test
    fun `when getHighlights succeeds then highlights preserve repository order without re-sorting`() = runTest {
        val bookId = "test-book-id"
        fakeHighlightsRepository.shouldGetAllHighlightsForBookFromDbThrowException = false
        fakeHighlightsRepository.highlightsToReturn = listOf(
            Highlight(
                id = "later",
                bookId = bookId,
                text = "later text",
                savedOnEpochMillis = fakeHighlightsRepository.fakeHighlightSavedOnDateTime
                    .plusMonths(2)
                    .atZone(ZoneId.systemDefault())
                    .toInstant()
                    .toEpochMilli()
            ),
            Highlight(
                id = "earlier",
                bookId = bookId,
                text = "earlier text",
                savedOnEpochMillis = fakeHighlightsRepository.fakeHighlightSavedOnDateTime
                    .atZone(ZoneId.systemDefault())
                    .toInstant()
                    .toEpochMilli()
            ),
            Highlight(
                id = "middle",
                bookId = bookId,
                text = "middle text",
                savedOnEpochMillis = fakeHighlightsRepository.fakeHighlightSavedOnDateTime
                    .plusMonths(1)
                    .atZone(ZoneId.systemDefault())
                    .toInstant()
                    .toEpochMilli()
            )
        )

        val viewModel = buildViewModel()
        viewModel.highlightsUIStateFlow.test {
            awaitItem()
            val finalState = awaitItem()

            assertEquals(listOf("later", "earlier", "middle"), finalState.highlights.map { it.id })
        }
    }

    @Test
    fun `when processing OnCameraPermissionDenied action then shows permission error`() = runTest {
        val viewModel = buildViewModel()
        viewModel.effects.test {
            viewModel.processAction(ViewHighlightsAction.OnCameraPermissionDenied)

            assertEquals(ViewHighlightsEffect.ShowCameraPermissionDenied, awaitItem())
        }

        assertFalse(viewModel.highlightsUIStateFlow.value.isLoading)
    }

    @Test
    fun `when processing other actions then does nothing`() = runTest {
        val viewModel = buildViewModel()
        advanceUntilIdle()
        val stateBeforeAction = viewModel.highlightsUIStateFlow.value

        viewModel.processAction(ViewHighlightsAction.OnBackPressed)
        advanceUntilIdle()

        assertEquals(stateBeforeAction, viewModel.highlightsUIStateFlow.value)
    }

    @Test
    fun `when delete action is processed then loading is set until it succeeds`() = runTest {
        fakeHighlightsRepository.deleteDelayMillis = 100L

        val viewModel = buildViewModel()
        viewModel.highlightsUIStateFlow.test {
            awaitItem()
            val stateWithHighlights = awaitItem()

            viewModel.processAction(
                ViewHighlightsAction.OnDeleteHighlight(stateWithHighlights.highlights.first().id)
            )
            assertTrue(awaitItem().isLoading)
            assertFalse(awaitItem().isLoading)
        }
    }

    @Test
    fun `when delete action succeeds then passes highlight to repository`() = runTest {
        val viewModel = buildViewModel()
        advanceUntilIdle()

        viewModel.processAction(
            ViewHighlightsAction.OnDeleteHighlight(
                viewModel.highlightsUIStateFlow.value.highlights.first().id
            )
        )
        advanceUntilIdle()

        assertEquals("test-highlight-id", fakeHighlightsRepository.deletedHighlightId)
    }

    @Test
    fun `when delete action fails then shows error message`() = runTest {
        fakeHighlightsRepository.shouldGetAllHighlightsForBookFromDbThrowException = false
        fakeHighlightsRepository.shouldDeleteHighlightFromDbThrowException = true

        val viewModel = buildViewModel()
        advanceUntilIdle()

        viewModel.effects.test {
            viewModel.processAction(
                ViewHighlightsAction.OnDeleteHighlight(
                    viewModel.highlightsUIStateFlow.value.highlights.first().id
                )
            )

            assertEquals(
                ViewHighlightsEffect.ShowMessage(R.string.delete_error_message),
                awaitItem()
            )
        }

        assertFalse(viewModel.highlightsUIStateFlow.value.isLoading)
    }

    @Test
    fun `when highlight is mapped to UI state then all fields are correct`() = runTest {
        fakeHighlightsRepository.shouldGetAllHighlightsForBookFromDbThrowException = false

        val viewModel = buildViewModel()
        viewModel.highlightsUIStateFlow.test {
            awaitItem()
            val state = awaitItem()

            val highlightUIState = state.highlights.first()
            assertEquals("test-highlight-id", highlightUIState.id)
            assertEquals("Test highlight text", highlightUIState.text)
            assertEquals("01-01-2023 12:00 PM", highlightUIState.savedOn)
        }
    }

    @Test
    fun `when OnExportHighlights action is processed then sets loading state to true`() = runTest {
        val viewModel = buildViewModel()
        advanceUntilIdle()

        viewModel.highlightsUIStateFlow.test {
            awaitItem()

            viewModel.processAction(ViewHighlightsAction.OnExportHighlights("test-book-id"))
            testScheduler.advanceUntilIdle()

            val loadingState = awaitItem()
            assertTrue(loadingState.isLoading)

            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `when OnExportHighlights action succeeds then emits share effect and clears loading`() = runTest {
        val viewModel = buildViewModel()
        viewModel.effects.test {
            viewModel.processAction(ViewHighlightsAction.OnExportHighlights("test-book-id"))
            testScheduler.advanceUntilIdle()

            val effect = awaitItem()
            assertTrue(effect is ViewHighlightsEffect.ShareHighlights)
            assertNotNull((effect as ViewHighlightsEffect.ShareHighlights).uri)
        }

        assertFalse(viewModel.highlightsUIStateFlow.value.isLoading)
    }

    @Test
    fun `when OnExportHighlights action fails then shows error and clears loading`() = runTest {
        fakeBooksRepository.shouldGetBookByIdFromDbThrowException = true

        val viewModel = buildViewModel()
        viewModel.effects.test {
            viewModel.processAction(ViewHighlightsAction.OnExportHighlights("test-book-id"))
            testScheduler.advanceUntilIdle()

            assertEquals(
                ViewHighlightsEffect.ShowMessage(R.string.export_error_message),
                awaitItem()
            )
        }

        assertFalse(viewModel.highlightsUIStateFlow.value.isLoading)
    }
}
