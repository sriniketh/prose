package com.sriniketh.feature_addhighlight

import android.net.Uri
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sriniketh.core_data.HighlightsRepository
import com.sriniketh.core_data.usecases.FormatCurrentDateTimeUseCase
import com.sriniketh.core_models.book.Highlight
import com.sriniketh.core_platform.DateTimeSource
import com.sriniketh.core_platform.FileSource
import com.sriniketh.core_platform.logTag
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.UUID
import javax.inject.Inject
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber

@HiltViewModel
class EditAndSaveHighlightViewModel @Inject constructor(
    private val dateTimeSource: DateTimeSource,
    private val textAnalyzer: TextAnalyzer,
    private val highlightsRepository: HighlightsRepository,
    private val formatCurrentDateTimeUseCase: FormatCurrentDateTimeUseCase,
    private val fileSource: FileSource
) : ViewModel() {

    private val _uiState: MutableStateFlow<EditAndSaveHighlightUiState> =
        MutableStateFlow(EditAndSaveHighlightUiState())
    internal val uiState: StateFlow<EditAndSaveHighlightUiState> =
        _uiState.asStateFlow()

    private val _effects = Channel<EditAndSaveHighlightEffect>(Channel.BUFFERED)
    internal val effects: Flow<EditAndSaveHighlightEffect> = _effects.receiveAsFlow()

    private var savedOnTimestamp: String? = null

    internal fun processImageForHighlightText(uri: Uri) {
        _uiState.update { state ->
            state.copy(isLoading = true)
        }
        viewModelScope.launch {
            try {
                val visionText = textAnalyzer.analyzeImage(uri)
                val highlightText = visionText.text.replace("\n", " ")
                Timber.d("${this.logTag()}: Transformed text: $highlightText")
                _uiState.update { state ->
                    state.copy(isLoading = false, highlightText = highlightText)
                }
            } catch (cancellationException: CancellationException) {
                throw cancellationException
            } catch (_: Exception) {
                _uiState.update { state ->
                    state.copy(isLoading = false)
                }
                _effects.trySend(
                    EditAndSaveHighlightEffect.ShowMessage(R.string.image_processing_failure_error_message)
                )
            } finally {
                withContext(NonCancellable) {
                    fileSource.deleteFile(uri)
                }
            }
        }
    }

    internal fun loadHighlightText(highlightId: String) {
        _uiState.update { state ->
            state.copy(isLoading = true, screenTitle = R.string.edit_highlight_title_text)
        }
        viewModelScope.launch {
            val result = highlightsRepository.loadHighlightFromDb(highlightId)
            if (result.isSuccess) {
                val highlight = result.getOrNull()
                _uiState.update { state ->
                    state.copy(
                        isLoading = false,
                        highlightText = highlight?.text.orEmpty()
                    )
                }
                savedOnTimestamp = highlight?.savedOnTimestamp
            } else {
                _uiState.update { state ->
                    state.copy(isLoading = false)
                }
                _effects.trySend(
                    EditAndSaveHighlightEffect.ShowMessage(R.string.image_processing_failure_error_message)
                )
            }
        }
    }

    internal fun updateHighlightText(highlightText: String) {
        _uiState.update { state ->
            state.copy(highlightText = highlightText)
        }
    }

    internal fun saveHighlight(bookId: String, highlightText: String) {
        saveHighlightToPersistence(bookId, highlightText)
    }

    internal fun updateHighlight(bookId: String, highlightText: String, highlightId: String) {
        saveHighlightToPersistence(
            bookId = bookId,
            highlightText = highlightText,
            highlightId = highlightId
        )
    }

    private fun saveHighlightToPersistence(
        bookId: String,
        highlightText: String,
        highlightId: String = UUID.randomUUID().toString()
    ) {
        viewModelScope.launch {
            _uiState.update { state ->
                state.copy(isLoading = true)
            }
            val result = highlightsRepository.insertHighlightIntoDb(
                highlight = Highlight(
                    id = highlightId,
                    bookId = bookId,
                    text = highlightText,
                    savedOnTimestamp = savedOnTimestamp
                        ?: formatCurrentDateTimeUseCase(dateTimeSource.now())
                )
            )
            if (result.isSuccess) {
                _uiState.update { state ->
                    state.copy(isLoading = false)
                }
                _effects.trySend(EditAndSaveHighlightEffect.HighlightSaved)
            } else if (result.isFailure) {
                _uiState.update { state ->
                    state.copy(isLoading = false)
                }
                _effects.trySend(EditAndSaveHighlightEffect.ShowMessage(R.string.save_highlight_error_message))
            }
        }
    }
}

internal data class EditAndSaveHighlightUiState(
    val isLoading: Boolean = false,
    @StringRes val screenTitle: Int = R.string.save_highlight_title_text,
    val highlightText: String = ""
)

internal sealed interface EditAndSaveHighlightEffect {
    data class ShowMessage(@StringRes val messageRes: Int) : EditAndSaveHighlightEffect
    data object HighlightSaved : EditAndSaveHighlightEffect
}
