package com.sriniketh.core_data.impl.fakes

import com.sriniketh.core_db.dao.HighlightDao
import com.sriniketh.core_db.entity.HighlightEntity
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf

class FakeHighlightDao : HighlightDao {

    var insertedHighlightEntity: HighlightEntity? = null
    var shouldInsertHighlightThrowException = false
    var shouldInsertHighlightSuspendForever = false
    override suspend fun insertHighlight(highlightEntity: HighlightEntity) {
        if (shouldInsertHighlightSuspendForever) awaitCancellation()
        if (shouldInsertHighlightThrowException) {
            throw RuntimeException("some error inserting highlight")
        }
        insertedHighlightEntity = highlightEntity
    }

    var highlightEntityToReturn: HighlightEntity? = null
    var shouldGetHighlightByIdThrowException = false
    var shouldGetHighlightByIdSuspendForever = false
    override suspend fun getHighlightById(id: String): HighlightEntity? {
        if (shouldGetHighlightByIdSuspendForever) awaitCancellation()
        if (shouldGetHighlightByIdThrowException) {
            throw RuntimeException("some error fetching highlight by id")
        }
        return highlightEntityToReturn
    }

    val highlightsInDb = mutableListOf<HighlightEntity>()
    var shouldGetAllHighlightsForBookThrowException = false
    var bookIdPassed: String? = null
    override fun getAllHighlightsForBook(bookId: String): Flow<List<HighlightEntity>> {
        bookIdPassed = bookId
        if (shouldGetAllHighlightsForBookThrowException) {
            return flow {
                throw RuntimeException("some error fetching all highlights")
            }
        }
        return flowOf(highlightsInDb)
    }

    var deletedHighlightId: String? = null
    var shouldDeleteHighlightThrowException = false
    var shouldDeleteHighlightSuspendForever = false
    override suspend fun deleteHighlightById(id: String) {
        if (shouldDeleteHighlightSuspendForever) awaitCancellation()
        if (shouldDeleteHighlightThrowException) {
            throw RuntimeException("some error deleting highlight")
        }
        deletedHighlightId = id
    }
}
