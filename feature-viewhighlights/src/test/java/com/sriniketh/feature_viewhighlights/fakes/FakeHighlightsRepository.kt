package com.sriniketh.feature_viewhighlights.fakes

import com.sriniketh.core_data.HighlightsRepository
import com.sriniketh.core_models.book.Highlight
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

class FakeHighlightsRepository : HighlightsRepository {

    var shouldGetAllHighlightsForBookFromDbThrowException = false
    var shouldDeleteHighlightFromDbThrowException = false
    var shouldFailAfterEmittingHighlights = false
    val bookIdsCollected = mutableListOf<String>()
    var deletedHighlightId: String? = null
    var deleteDelayMillis = 0L

    val fakeHighlightSavedOnDateTime: LocalDateTime = LocalDateTime.of(2023, 1, 1, 12, 0)

    private val fakeHighlight = Highlight(
        id = "test-highlight-id",
        bookId = "test-book-id",
        text = "Test highlight text",
        savedOnEpochMillis = fakeHighlightSavedOnDateTime
            .atZone(ZoneId.systemDefault())
            .toInstant()
            .toEpochMilli()
    )

    var highlightsToReturn: List<Highlight> = listOf(fakeHighlight)

    override suspend fun insertHighlightIntoDb(highlight: Highlight): Result<Unit> = Result.success(Unit)

    override suspend fun loadHighlightFromDb(highlightId: String): Result<Highlight> = Result.success(fakeHighlight)

    override fun getAllHighlightsForBookFromDb(bookId: String): Flow<Result<List<Highlight>>> = flow {
        bookIdsCollected.add(bookId)
        if (shouldGetAllHighlightsForBookFromDbThrowException) {
            emit(Result.failure(RuntimeException("Get all highlights failed")))
        } else {
            emit(Result.success(highlightsToReturn))
            if (shouldFailAfterEmittingHighlights) {
                emit(Result.failure(RuntimeException("Get all highlights failed")))
            }
        }
    }

    override suspend fun deleteHighlightFromDb(highlightId: String): Result<Unit> {
        deletedHighlightId = highlightId
        delay(deleteDelayMillis)
        return if (shouldDeleteHighlightFromDbThrowException) {
            Result.failure(RuntimeException("Delete highlight failed"))
        } else {
            Result.success(Unit)
        }
    }
}
