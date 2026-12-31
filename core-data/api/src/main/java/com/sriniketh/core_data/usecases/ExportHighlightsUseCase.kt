package com.sriniketh.core_data.usecases

import android.net.Uri
import com.sriniketh.core_data.BooksRepository
import com.sriniketh.core_data.HighlightsRepository
import com.sriniketh.core_data.models.BookInfoExport
import com.sriniketh.core_data.models.HighlightExport
import com.sriniketh.core_data.models.HighlightsExport
import com.sriniketh.core_platform.FileSource
import javax.inject.Inject
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@OptIn(ExperimentalSerializationApi::class)
private val exportJson = Json {
    prettyPrint = true
    prettyPrintIndent = "  "
    explicitNulls = false
}

private val unsafeFileNameCharacters = Regex("[^\\p{L}\\p{M}\\p{N}_-]+")
private const val MAX_FILE_NAME_TITLE_LENGTH = 60

class ExportHighlightsUseCase @Inject constructor(
    private val booksRepository: BooksRepository,
    private val highlightsRepository: HighlightsRepository,
    private val fileSource: FileSource,
    private val formatHighlightTimestampUseCase: FormatHighlightTimestampUseCase
) {
    suspend operator fun invoke(bookId: String): Result<Uri> = try {
        val book = booksRepository.getBookByIdFromDb(bookId).getOrThrow()
        val highlights = highlightsRepository.getAllHighlightsForBookFromDb(bookId).first().getOrThrow()

        val export = HighlightsExport(
            id = book.id,
            info = BookInfoExport(
                title = book.info.title,
                subtitle = book.info.subtitle,
                authors = book.info.authors,
                thumbnailLink = book.info.thumbnailLink,
                publisher = book.info.publisher,
                publishedDate = book.info.publishedDate,
                description = book.info.description,
                pageCount = book.info.pageCount,
                averageRating = book.info.averageRating,
                ratingsCount = book.info.ratingsCount
            ),
            highlights = highlights.map { highlight ->
                HighlightExport(
                    id = highlight.id,
                    bookId = highlight.bookId,
                    text = highlight.text,
                    savedOnTimestamp = formatHighlightTimestampUseCase(highlight.savedOnEpochMillis)
                )
            }
        )

        val json = exportJson.encodeToString(export)

        val sanitizedTitle = book.info.title
            .lowercase()
            .replace(unsafeFileNameCharacters, "_")
            .take(MAX_FILE_NAME_TITLE_LENGTH)
            .trim('_')
        val fileName = "${sanitizedTitle}_${book.id}_export.json"
        val uri = fileSource.writeToFile(fileName, json)
        Result.success(uri)
    } catch (cancellationException: CancellationException) {
        throw cancellationException
    } catch (exception: Exception) {
        Result.failure(exception)
    }
}
