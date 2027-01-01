package com.sriniketh.feature_searchbooks

import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.test
import com.sriniketh.feature_searchbooks.fakes.FakeBooksRepository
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
class BookInfoViewModelTest {

    private lateinit var fakeBooksRepository: FakeBooksRepository

    @Before
    fun setup() {
        Dispatchers.setMain(StandardTestDispatcher())
        fakeBooksRepository = FakeBooksRepository()
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun buildViewModel() = BookInfoViewModel(
        booksRepository = fakeBooksRepository,
        savedStateHandle = SavedStateHandle(mapOf("bookId" to "test-volume-id"))
    )

    @Test
    fun `when created then book detail is loaded once for the book id in saved state`() = runTest {
        val viewModel = buildViewModel()
        assertTrue(viewModel.uiState.value.isLoading)
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.isLoading)
        assertEquals(listOf("test-volume-id"), fakeBooksRepository.volumeIdsFetched)
    }

    @Test
    fun `when get book detail succeeds then book info and can add to shelf are set`() = runTest {
        fakeBooksRepository.doesBookExistResult = false
        val viewModel = buildViewModel()
        advanceUntilIdle()

        val successState = viewModel.uiState.value
        assertFalse(successState.isLoading)
        assertNotNull(successState.book)
        assertEquals("Test Title", successState.book?.title)
        assertTrue(successState.canAddToShelf)
    }

    @Test
    fun `when get book detail succeeds and book exists then can add to shelf is set to false`() = runTest {
        fakeBooksRepository.doesBookExistResult = true
        val viewModel = buildViewModel()
        advanceUntilIdle()

        val successState = viewModel.uiState.value
        assertFalse(successState.isLoading)
        assertNotNull(successState.book)
        assertFalse(successState.canAddToShelf)
    }

    @Test
    fun `when get book detail fails then loading is set to false and error is shown`() = runTest {
        fakeBooksRepository.shouldFetchBookInfoThrowException = true

        val viewModel = buildViewModel()
        advanceUntilIdle()

        assertEquals(
            BookInfoUiState(errorMessage = R.string.book_info_load_error_message),
            viewModel.uiState.value
        )
    }

    @Test
    fun `when load is retried after a failure then error is cleared and book is loaded`() = runTest {
        fakeBooksRepository.shouldFetchBookInfoThrowException = true
        val viewModel = buildViewModel()
        advanceUntilIdle()
        fakeBooksRepository.shouldFetchBookInfoThrowException = false

        viewModel.retryLoadBookDetail()
        assertEquals(BookInfoUiState(isLoading = true), viewModel.uiState.value)
        advanceUntilIdle()

        val loadedState = viewModel.uiState.value
        assertFalse(loadedState.isLoading)
        assertNull(loadedState.errorMessage)
        assertEquals("Test Title", loadedState.book?.title)
        assertEquals(listOf("test-volume-id", "test-volume-id"), fakeBooksRepository.volumeIdsFetched)
    }

    @Test
    fun `when add book to shelf is called then repository insert is invoked`() = runTest {
        fakeBooksRepository.doesBookExistResult = false
        val viewModel = buildViewModel()
        advanceUntilIdle()

        val currentState = viewModel.uiState.value
        assertNotNull(currentState.book)
        assertTrue(currentState.canAddToShelf)

        viewModel.addBookToShelf()
        advanceUntilIdle()

        assertNotNull(fakeBooksRepository.insertedBook)
        assertEquals("test-id", fakeBooksRepository.insertedBook?.id)
    }

    @Test
    fun `when add book to shelf succeeds then can add to shelf becomes false`() = runTest {
        fakeBooksRepository.doesBookExistResult = false
        val viewModel = buildViewModel()
        advanceUntilIdle()

        val beforeAddState = viewModel.uiState.value
        assertTrue(beforeAddState.canAddToShelf)

        viewModel.addBookToShelf()
        advanceUntilIdle()

        val afterAddState = viewModel.uiState.value
        assertFalse(afterAddState.canAddToShelf)
    }

    @Test
    fun `when add book to shelf succeeds then navigate to bookshelf effect is emitted`() = runTest {
        fakeBooksRepository.doesBookExistResult = false
        val viewModel = buildViewModel()
        advanceUntilIdle()

        viewModel.effects.test {
            viewModel.addBookToShelf()

            assertEquals(
                BookInfoEffect.NavigateToBookshelf,
                awaitItem()
            )
        }
    }

    @Test
    fun `when add book to shelf is called then loading state is set to true`() = runTest {
        fakeBooksRepository.doesBookExistResult = false
        val viewModel = buildViewModel()
        advanceUntilIdle()

        viewModel.uiState.test {
            val currentState = awaitItem()
            assertFalse(currentState.isLoading)

            viewModel.addBookToShelf()

            val loadingState = awaitItem()
            assertTrue(loadingState.isLoading)

            skipItems(1)
        }
    }

    @Test
    fun `when add book to shelf fails then loading is set to false and error is shown`() = runTest {
        fakeBooksRepository.doesBookExistResult = false
        fakeBooksRepository.shouldInsertBookIntoDboThrowException = true
        val viewModel = buildViewModel()
        advanceUntilIdle()

        viewModel.effects.test {
            viewModel.addBookToShelf()

            assertEquals(
                BookInfoEffect.ShowMessage(R.string.add_to_bookshelf_error_message),
                awaitItem()
            )
        }

        val finalState = viewModel.uiState.value
        assertFalse(finalState.isLoading)
        assertTrue(finalState.canAddToShelf)
    }

    @Test
    fun `when get book detail succeeds then book id is passed to does book exist in db`() = runTest {
        buildViewModel()
        advanceUntilIdle()

        assertEquals("test-id", fakeBooksRepository.bookIdPassed)
    }
}
