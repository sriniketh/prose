package com.sriniketh.feature_viewhighlights.fakes

import com.sriniketh.core_data.HighlightsRepository
import com.sriniketh.core_models.book.Highlight
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

class FakeHighlightsRepository : HighlightsRepository {

    var shouldDeleteFail = false
    val deletedHighlightIds = mutableListOf<String>()

    val fakeHighlight = Highlight(
        id = "test-highlight-id",
        bookId = "test-book-id",
        text = "Test highlight text",
        savedOnEpochMillis = 1_672_531_200_000L
    )

    override suspend fun insertHighlightIntoDb(highlight: Highlight): Result<Unit> = Result.success(Unit)

    override suspend fun loadHighlightFromDb(highlightId: String): Result<Highlight> = Result.success(fakeHighlight)

    override fun getAllHighlightsForBookFromDb(bookId: String): Flow<Result<List<Highlight>>> =
        flowOf(Result.success(listOf(fakeHighlight)))

    override suspend fun deleteHighlightFromDb(highlightId: String): Result<Unit> {
        deletedHighlightIds.add(highlightId)
        return if (shouldDeleteFail) {
            Result.failure(RuntimeException("Delete highlight failed"))
        } else {
            Result.success(Unit)
        }
    }
}
