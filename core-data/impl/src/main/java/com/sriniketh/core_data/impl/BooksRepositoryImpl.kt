package com.sriniketh.core_data.impl

import com.sriniketh.core_data.BooksRepository
import com.sriniketh.core_data.impl.transformers.asBook
import com.sriniketh.core_data.impl.transformers.asBookEntity
import com.sriniketh.core_data.impl.transformers.asBookSearchResult
import com.sriniketh.core_db.dao.BookDao
import com.sriniketh.core_models.book.Book
import com.sriniketh.core_models.search.BookSearch
import com.sriniketh.core_platform.logTag
import com.sriniketh.prose.core_network.BooksRemoteDataSource
import javax.inject.Inject
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import timber.log.Timber

class BooksRepositoryImpl @Inject constructor(
    private val remoteBookDataSource: BooksRemoteDataSource,
    private val localBookDataSource: BookDao
) : BooksRepository {

    override suspend fun searchForBooks(searchQuery: String): Result<BookSearch> = try {
        val books = remoteBookDataSource.getVolumes(searchQuery).asBookSearchResult()
        Result.success(books)
    } catch (cancellationException: CancellationException) {
        throw cancellationException
    } catch (exception: Exception) {
        Timber.e(exception, this.logTag())
        Result.failure(exception)
    }

    override suspend fun fetchBookInfo(volumeId: String): Result<Book> = try {
        val book = remoteBookDataSource.getVolume(volumeId).asBook()
        Result.success(book)
    } catch (cancellationException: CancellationException) {
        throw cancellationException
    } catch (exception: Exception) {
        Timber.e(exception, this.logTag())
        Result.failure(exception)
    }

    override suspend fun insertBookIntoDb(book: Book): Result<Unit> = try {
        localBookDataSource.insertBook(book.asBookEntity())
        Result.success(Unit)
    } catch (cancellationException: CancellationException) {
        throw cancellationException
    } catch (exception: Exception) {
        Timber.e(exception, this.logTag())
        Result.failure(exception)
    }

    override suspend fun doesBookExistInDb(bookId: String): Boolean = try {
        localBookDataSource.doesBookExist(bookId)
    } catch (cancellationException: CancellationException) {
        throw cancellationException
    } catch (exception: Exception) {
        Timber.e(exception, this.logTag())
        false
    }

    override fun getAllSavedBooksFromDb(): Flow<Result<List<Book>>> = localBookDataSource.getAllBooks()
        .map { entities ->
            Result.success(entities.map { entity -> entity.asBook() })
        }
        .catch { exception ->
            Timber.e(exception, this.logTag())
            emit(Result.failure(exception))
        }

    override suspend fun getBookByIdFromDb(bookId: String): Result<Book> = try {
        val entity = localBookDataSource.getBookById(bookId)
        if (entity != null) {
            Result.success(entity.asBook())
        } else {
            Result.failure(NoSuchElementException("Book not found: $bookId"))
        }
    } catch (cancellationException: CancellationException) {
        throw cancellationException
    } catch (exception: Exception) {
        Timber.e(exception, this.logTag())
        Result.failure(exception)
    }

    override suspend fun deleteBookFromDb(book: Book): Result<Unit> = try {
        localBookDataSource.deleteBook(book.asBookEntity())
        Result.success(Unit)
    } catch (cancellationException: CancellationException) {
        throw cancellationException
    } catch (exception: Exception) {
        Timber.e(exception, this.logTag())
        Result.failure(exception)
    }
}
