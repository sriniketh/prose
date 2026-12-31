package com.sriniketh.feature_bookshelf.fakes

import com.sriniketh.core_data.BooksRepository
import com.sriniketh.core_models.book.Book
import com.sriniketh.core_models.book.BookInfo
import com.sriniketh.core_models.search.BookSearch
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf

class FakeBooksRepository : BooksRepository {

    var shouldGetAllSavedBooksFromDbThrowException = false
    var shouldDeleteBookFromDbThrowException = false

    private val fakeBook = Book(
        id = "test-id",
        info = BookInfo(
            title = "Test Title",
            subtitle = "Test Subtitle",
            authors = listOf("Test Author"),
            thumbnailLink = "test-thumbnail",
            publisher = "Test Publisher",
            publishedDate = "2023",
            description = "Test Description",
            pageCount = 200,
            averageRating = 4.5,
            ratingsCount = 100
        )
    )

    val savedBooksFlow = MutableStateFlow<Result<List<Book>>>(Result.success(listOf(fakeBook)))

    override suspend fun searchForBooks(searchQuery: String): Result<BookSearch> =
        Result.success(BookSearch(items = listOf(fakeBook)))

    override suspend fun fetchBookInfo(volumeId: String): Result<Book> = Result.success(fakeBook)

    override suspend fun insertBookIntoDb(book: Book): Result<Unit> = Result.success(Unit)

    override suspend fun doesBookExistInDb(bookId: String): Boolean = false

    override fun getAllSavedBooksFromDb(): Flow<Result<List<Book>>> = if (shouldGetAllSavedBooksFromDbThrowException) {
        flowOf(Result.failure(RuntimeException("Get all books failed")))
    } else {
        savedBooksFlow
    }

    override suspend fun getBookByIdFromDb(bookId: String): Result<Book> = Result.success(fakeBook)

    override suspend fun deleteBookFromDb(book: Book): Result<Unit> = if (shouldDeleteBookFromDbThrowException) {
        Result.failure(RuntimeException("Delete book failed"))
    } else {
        Result.success(Unit)
    }
}
