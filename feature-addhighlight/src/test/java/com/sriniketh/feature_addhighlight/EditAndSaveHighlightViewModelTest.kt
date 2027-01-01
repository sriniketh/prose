package com.sriniketh.feature_addhighlight

import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModelStore
import app.cash.turbine.test
import com.sriniketh.feature_addhighlight.fakes.FakeDateTimeSource
import com.sriniketh.feature_addhighlight.fakes.FakeFileSource
import com.sriniketh.feature_addhighlight.fakes.FakeHighlightsRepository
import com.sriniketh.feature_addhighlight.fakes.FakeTextAnalyzer
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import java.time.ZoneId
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

private const val IMAGE_URI = "content://test/image.jpg"
private const val HIGHLIGHT_ID = "highlight-id"

@OptIn(ExperimentalCoroutinesApi::class)
class EditAndSaveHighlightViewModelTest {
    private lateinit var fakeDateTimeSource: FakeDateTimeSource
    private lateinit var fakeTextAnalyzer: FakeTextAnalyzer
    private lateinit var fakeHighlightsRepository: FakeHighlightsRepository
    private lateinit var fakeFileSource: FakeFileSource
    private lateinit var viewModel: EditAndSaveHighlightViewModel
    private val imageUri = mockk<Uri>()
    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        fakeDateTimeSource = FakeDateTimeSource()
        fakeTextAnalyzer = FakeTextAnalyzer()
        fakeHighlightsRepository = FakeHighlightsRepository()
        fakeFileSource = FakeFileSource()

        mockkStatic(Uri::class)
        every { Uri.parse(IMAGE_URI) } returns imageUri

        viewModel = buildViewModel()
    }

    @After
    fun tearDown() {
        unmockkStatic(Uri::class)
        Dispatchers.resetMain()
    }

    private fun buildViewModel(savedStateHandle: SavedStateHandle = SavedStateHandle()) = EditAndSaveHighlightViewModel(
        dateTimeSource = fakeDateTimeSource,
        textAnalyzer = fakeTextAnalyzer,
        highlightsRepository = fakeHighlightsRepository,
        fileSource = fakeFileSource,
        savedStateHandle = savedStateHandle,
        ioDispatcher = testDispatcher
    )

    private fun newHighlightSavedState() = SavedStateHandle(mapOf("uri" to IMAGE_URI))

    private fun existingHighlightSavedState() = SavedStateHandle(mapOf("highlightId" to HIGHLIGHT_ID))

    @Test
    fun `when initialized then state has correct defaults`() = runTest {
        viewModel.uiState.test {
            val initialState = awaitItem()

            assertFalse(initialState.isLoading)
            assertEquals(R.string.save_highlight_title_text, initialState.screenTitle)
            assertEquals("", initialState.highlightText)
        }
    }

    @Test
    fun `when update highlight text is called then text is updated`() = runTest {
        val newText = "Updated highlight text"

        viewModel.uiState.test {
            awaitItem()

            viewModel.updateHighlightText(newText)

            val updatedState = awaitItem()
            assertEquals(newText, updatedState.highlightText)
        }
    }

    @Test
    fun `when save highlight is called then loading is set to true`() = runTest {
        viewModel.uiState.test {
            val initialState = awaitItem()
            assertFalse(initialState.isLoading)

            viewModel.saveHighlight("book-id", "highlight text")

            val loadingState = awaitItem()
            assertTrue(loadingState.isLoading)

            skipItems(1)
        }
    }

    @Test
    fun `when save highlight succeeds then highlight saved effect is emitted`() = runTest {
        viewModel.effects.test {
            viewModel.saveHighlight("book-id", "highlight text")

            assertEquals(EditAndSaveHighlightEffect.HighlightSaved, awaitItem())
        }

        assertFalse(viewModel.uiState.value.isLoading)
    }

    @Test
    fun `when save highlight succeeds then highlight is inserted with correct fields`() = runTest {
        viewModel.saveHighlight("book-id", "highlight text")
        advanceUntilIdle()

        val insertedHighlight = fakeHighlightsRepository.insertedHighlight
        assertEquals("book-id", insertedHighlight?.bookId)
        assertEquals("highlight text", insertedHighlight?.text)
        assertTrue(insertedHighlight?.id.orEmpty().isNotBlank())
        assertEquals(
            fakeDateTimeSource.currentTime.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(),
            insertedHighlight?.savedOnEpochMillis
        )
    }

    @Test
    fun `when save highlight fails then error is shown`() = runTest {
        fakeHighlightsRepository.shouldInsertHighlightIntoDbThrowException = true

        viewModel.effects.test {
            viewModel.saveHighlight("book-id", "highlight text")

            assertEquals(
                EditAndSaveHighlightEffect.ShowMessage(R.string.save_highlight_error_message),
                awaitItem()
            )
        }

        assertFalse(viewModel.uiState.value.isLoading)
    }

    @Test
    fun `when update highlight is called then loading is set to true`() = runTest {
        viewModel.uiState.test {
            val initialState = awaitItem()
            assertFalse(initialState.isLoading)

            viewModel.updateHighlight("book-id", "updated highlight text", "highlight-id")

            val loadingState = awaitItem()
            assertTrue(loadingState.isLoading)

            skipItems(1)
        }
    }

    @Test
    fun `when update highlight succeeds then highlight saved effect is emitted`() = runTest {
        viewModel.effects.test {
            viewModel.updateHighlight("book-id", "updated highlight text", "highlight-id")

            assertEquals(EditAndSaveHighlightEffect.HighlightSaved, awaitItem())
        }

        assertFalse(viewModel.uiState.value.isLoading)
    }

    @Test
    fun `when update highlight succeeds then highlight is inserted with provided highlight id`() = runTest {
        viewModel.updateHighlight("book-id", "updated highlight text", "highlight-id")
        advanceUntilIdle()

        val insertedHighlight = fakeHighlightsRepository.insertedHighlight
        assertEquals("highlight-id", insertedHighlight?.id)
        assertEquals("book-id", insertedHighlight?.bookId)
        assertEquals("updated highlight text", insertedHighlight?.text)
    }

    @Test
    fun `when highlight was loaded then updating it preserves the original saved on timestamp`() = runTest {
        val editViewModel = buildViewModel(existingHighlightSavedState())
        advanceUntilIdle()

        editViewModel.updateHighlight("book-id", "edited highlight text", HIGHLIGHT_ID)
        advanceUntilIdle()

        assertEquals(
            1_672_531_200_000L,
            fakeHighlightsRepository.insertedHighlight?.savedOnEpochMillis
        )
    }

    @Test
    fun `when update highlight fails then error is shown`() = runTest {
        fakeHighlightsRepository.shouldInsertHighlightIntoDbThrowException = true

        viewModel.effects.test {
            viewModel.updateHighlight("book-id", "updated highlight text", "highlight-id")

            assertEquals(
                EditAndSaveHighlightEffect.ShowMessage(R.string.save_highlight_error_message),
                awaitItem()
            )
        }

        assertFalse(viewModel.uiState.value.isLoading)
    }

    @Test
    fun `when created with an image uri then image is analyzed once and kept`() = runTest {
        fakeTextAnalyzer.textToReturn = "Line one\nLine two\nLine three"

        val captureViewModel = buildViewModel(newHighlightSavedState())
        assertTrue(captureViewModel.uiState.value.isLoading)
        advanceUntilIdle()

        assertEquals(
            EditAndSaveHighlightUiState(
                isLoading = false,
                screenTitle = R.string.save_highlight_title_text,
                highlightText = "Line one Line two Line three"
            ),
            captureViewModel.uiState.value
        )
        assertEquals(listOf(imageUri), fakeTextAnalyzer.analyzedUris)
        assertEquals(emptyList<Uri>(), fakeFileSource.deletedUris)
    }

    @Test
    fun `when image analysis fails then error is shown and image is kept`() = runTest {
        fakeTextAnalyzer.shouldThrowException = true

        val captureViewModel = buildViewModel(newHighlightSavedState())

        captureViewModel.effects.test {
            assertEquals(
                EditAndSaveHighlightEffect.ShowMessage(R.string.image_processing_failure_error_message),
                awaitItem()
            )
        }
        assertFalse(captureViewModel.uiState.value.isLoading)
        assertEquals(emptyList<Uri>(), fakeFileSource.deletedUris)
    }

    @Test
    fun `when cleared after recognizing text then image is deleted`() = runTest {
        val captureViewModel = buildViewModel(newHighlightSavedState())
        advanceUntilIdle()

        ViewModelStore().apply { put("key", captureViewModel) }.clear()
        advanceUntilIdle()

        assertEquals(listOf(imageUri), fakeFileSource.deletedUris)
    }

    @Test
    fun `when cleared after restoring a draft then image is deleted`() = runTest {
        val savedStateHandle = newHighlightSavedState()
        buildViewModel(savedStateHandle)
        advanceUntilIdle()
        val recreatedViewModel = buildViewModel(savedStateHandle)

        ViewModelStore().apply { put("key", recreatedViewModel) }.clear()
        advanceUntilIdle()

        assertEquals(listOf(imageUri), fakeFileSource.deletedUris)
    }

    @Test
    fun `when cleared while editing an existing highlight then nothing is deleted`() = runTest {
        val editViewModel = buildViewModel(existingHighlightSavedState())
        advanceUntilIdle()

        ViewModelStore().apply { put("key", editViewModel) }.clear()
        advanceUntilIdle()

        assertEquals(emptyList<Uri>(), fakeFileSource.deletedUris)
    }

    @Test
    fun `when recreated after recognizing text then text is kept and image is not analyzed again`() = runTest {
        val savedStateHandle = newHighlightSavedState()
        buildViewModel(savedStateHandle)
        advanceUntilIdle()

        val recreatedViewModel = buildViewModel(savedStateHandle)
        advanceUntilIdle()

        assertEquals("Fake analyzed text from image", recreatedViewModel.uiState.value.highlightText)
        assertEquals(1, fakeTextAnalyzer.analyzedUris.size)
    }

    @Test
    fun `when created with a highlight id then highlight is loaded once with the edit title`() = runTest {
        val editViewModel = buildViewModel(existingHighlightSavedState())
        assertTrue(editViewModel.uiState.value.isLoading)
        advanceUntilIdle()

        assertEquals(
            EditAndSaveHighlightUiState(
                isLoading = false,
                screenTitle = R.string.edit_highlight_title_text,
                highlightText = "Test highlight text"
            ),
            editViewModel.uiState.value
        )
        assertEquals(listOf(HIGHLIGHT_ID), fakeHighlightsRepository.loadedHighlightIds)
    }

    @Test
    fun `when loading the highlight fails then error is shown`() = runTest {
        fakeHighlightsRepository.shouldLoadHighlightFromDbThrowException = true

        val editViewModel = buildViewModel(existingHighlightSavedState())

        editViewModel.effects.test {
            assertEquals(
                EditAndSaveHighlightEffect.ShowMessage(R.string.image_processing_failure_error_message),
                awaitItem()
            )
        }
        assertFalse(editViewModel.uiState.value.isLoading)
    }

    @Test
    fun `when recreated after editing recognized text then edits are kept and image is not analyzed again`() = runTest {
        val savedStateHandle = newHighlightSavedState()
        val originalViewModel = buildViewModel(savedStateHandle)
        advanceUntilIdle()
        originalViewModel.updateHighlightText("edited text")

        val recreatedViewModel = buildViewModel(savedStateHandle)
        advanceUntilIdle()

        assertEquals(
            EditAndSaveHighlightUiState(
                screenTitle = R.string.save_highlight_title_text,
                highlightText = "edited text"
            ),
            recreatedViewModel.uiState.value
        )
        assertEquals(1, fakeTextAnalyzer.analyzedUris.size)
    }

    @Test
    fun `when recreated before the image was analyzed then image is analyzed again`() = runTest {
        val savedStateHandle = newHighlightSavedState()
        buildViewModel(savedStateHandle)

        val recreatedViewModel = buildViewModel(savedStateHandle)
        advanceUntilIdle()

        assertEquals("Fake analyzed text from image", recreatedViewModel.uiState.value.highlightText)
    }

    @Test
    fun `when recreated after editing an existing highlight then edits title and saved on time are kept`() = runTest {
        val savedStateHandle = existingHighlightSavedState()
        val originalViewModel = buildViewModel(savedStateHandle)
        advanceUntilIdle()
        originalViewModel.updateHighlightText("edited text")

        val recreatedViewModel = buildViewModel(savedStateHandle)
        advanceUntilIdle()

        assertEquals(
            EditAndSaveHighlightUiState(
                screenTitle = R.string.edit_highlight_title_text,
                highlightText = "edited text"
            ),
            recreatedViewModel.uiState.value
        )
        assertEquals(listOf(HIGHLIGHT_ID), fakeHighlightsRepository.loadedHighlightIds)

        recreatedViewModel.updateHighlight("book-id", "edited text", HIGHLIGHT_ID)
        advanceUntilIdle()

        assertEquals(1_672_531_200_000L, fakeHighlightsRepository.insertedHighlight?.savedOnEpochMillis)
    }
}
