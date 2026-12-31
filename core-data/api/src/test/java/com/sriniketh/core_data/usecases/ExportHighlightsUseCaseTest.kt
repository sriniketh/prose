package com.sriniketh.core_data.usecases

import com.sriniketh.core_data.fakes.FakeBooksRepository
import com.sriniketh.core_data.fakes.FakeFileSource
import com.sriniketh.core_data.fakes.FakeHighlightsRepository
import com.sriniketh.core_data.models.HighlightsExport
import com.sriniketh.core_models.book.Book
import com.sriniketh.core_models.book.BookInfo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ExportHighlightsUseCaseTest {

    private lateinit var fakeBooksRepository: FakeBooksRepository
    private lateinit var fakeHighlightsRepository: FakeHighlightsRepository
    private lateinit var fakeFileSource: FakeFileSource
    private lateinit var useCase: ExportHighlightsUseCase

    @Before
    fun setup() {
        fakeBooksRepository = FakeBooksRepository()
        fakeHighlightsRepository = FakeHighlightsRepository()
        fakeFileSource = FakeFileSource()
        useCase = ExportHighlightsUseCase(
            fakeBooksRepository,
            fakeHighlightsRepository,
            fakeFileSource,
            FormatHighlightTimestampUseCase()
        )
    }

    @Test
    fun `when invoked with valid bookId then returns success with uri`() = runTest {
        val result = useCase("test-book-id")
        assertTrue(result.isSuccess)
        assertNotNull(result.getOrThrow())
    }

    @Test
    fun `when invoked then writes json with all book fields and highlights to cache`() = runTest {
        useCase("test-book-id")
        val writtenContent = fakeFileSource.lastWrittenContent!!
        assertTrue(writtenContent.contains("\"title\""))
        assertTrue(writtenContent.contains("Test Title"))
        assertTrue(writtenContent.contains("\"authors\""))
        assertTrue(writtenContent.contains("Test Author"))
        assertTrue(writtenContent.contains("\"publisher\""))
        assertTrue(writtenContent.contains("\"highlights\""))
        assertTrue(writtenContent.contains("Test highlight text"))
        assertEquals("test_title_test-id_export.json", fakeFileSource.lastWrittenFileName)
    }

    @Test
    fun `propagates CancellationException instead of returning a failure result when the caller is cancelled`() =
        runTest {
            fakeBooksRepository.shouldGetBookByIdFromDbSuspendForever = true
            var thrown: Throwable? = null

            val job = launch {
                try {
                    useCase("test-book-id")
                } catch (throwable: Throwable) {
                    thrown = throwable
                }
            }
            runCurrent()
            job.cancel()
            job.join()

            assertTrue(thrown is CancellationException)
        }

    @Test
    fun `when book not found then returns failure`() = runTest {
        fakeBooksRepository.shouldGetBookByIdFromDbThrowException = true
        val result = useCase("nonexistent-id")
        assertTrue(result.isFailure)
    }

    @Test
    fun `when highlights retrieval fails then returns failure`() = runTest {
        fakeHighlightsRepository.shouldGetAllHighlightsForBookFromDbThrowException = true
        val result = useCase("test-book-id")
        assertTrue(result.isFailure)
    }

    @Test
    fun `when file write fails then returns failure`() = runTest {
        fakeFileSource.shouldWriteToFileFail = true
        val result = useCase("test-book-id")
        assertTrue(result.isFailure)
    }

    @Test
    fun `written json round-trips back into HighlightsExport`() = runTest {
        useCase("test-book-id")
        val writtenContent = fakeFileSource.lastWrittenContent!!
        val decoded = Json.decodeFromString<HighlightsExport>(writtenContent)
        assertEquals("Test Title", decoded.info.title)
        assertEquals("Test Author", decoded.info.authors[0])
        assertEquals("Test highlight text", decoded.highlights[0].text)
    }

    @Test
    fun `written json omits null optional book fields rather than emitting nulls`() = runTest {
        fakeBooksRepository.fakeBookToReturn = Book(
            id = "test-id",
            info = BookInfo(
                title = "Test Title",
                subtitle = null,
                authors = listOf("Test Author"),
                thumbnailLink = null,
                publisher = null,
                publishedDate = null,
                description = null,
                pageCount = null,
                averageRating = null,
                ratingsCount = null
            )
        )
        useCase("test-book-id")
        val writtenContent = fakeFileSource.lastWrittenContent!!
        assertFalse(writtenContent.contains("null"))
        assertFalse(writtenContent.contains("\"publisher\""))
        assertFalse(writtenContent.contains("\"subtitle\""))
    }

    @Test
    fun `when book title contains path traversal sequence then filename is sanitized`() = runTest {
        assertEquals("book_escape_test-id_export.json", exportedFileNameFor(title = "Book../Escape"))
    }

    @Test
    fun `when book title contains forward slash then filename is sanitized`() = runTest {
        assertEquals("tcp_ip_illustrated_test-id_export.json", exportedFileNameFor(title = "TCP/IP Illustrated"))
    }

    @Test
    fun `when book title contains special characters then filename keeps only safe characters`() = runTest {
        assertEquals("book_test-id_export.json", exportedFileNameFor(title = "Book@#$%^&*()={}/\\:;'\"<>?|"))
    }

    @Test
    fun `when book title is in a non-latin script then filename keeps its letters`() = runTest {
        assertEquals("война_и_мир_test-id_export.json", exportedFileNameFor(title = "Война и мир"))
        assertEquals("हिन्दी_test-id_export.json", exportedFileNameFor(title = "हिन्दी"))
    }

    @Test
    fun `when different books have titles that sanitize the same then filenames are different`() = runTest {
        val firstFileName = exportedFileNameFor(title = "Book!!!", id = "first-id")
        val secondFileName = exportedFileNameFor(title = "Book@@@", id = "second-id")

        assertEquals("book_first-id_export.json", firstFileName)
        assertEquals("book_second-id_export.json", secondFileName)
    }

    @Test
    fun `when book title is very long then filename is truncated but keeps the book id`() = runTest {
        assertEquals("${"a".repeat(60)}_test-id_export.json", exportedFileNameFor(title = "a".repeat(300)))
    }

    private suspend fun exportedFileNameFor(title: String, id: String = "test-id"): String? {
        fakeBooksRepository.fakeBookToReturn = Book(
            id = id,
            info = BookInfo(
                title = title,
                subtitle = null,
                authors = listOf("Test Author"),
                thumbnailLink = null,
                publisher = null,
                publishedDate = null,
                description = null,
                pageCount = null,
                averageRating = null,
                ratingsCount = null
            )
        )
        assertTrue(useCase(id).isSuccess)
        return fakeFileSource.lastWrittenFileName
    }
}
