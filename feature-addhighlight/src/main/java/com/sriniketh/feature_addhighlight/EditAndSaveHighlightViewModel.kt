package com.sriniketh.feature_addhighlight

import android.net.Uri
import androidx.annotation.StringRes
import androidx.core.net.toUri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sriniketh.core_data.HighlightsRepository
import com.sriniketh.core_models.book.Highlight
import com.sriniketh.core_platform.DateTimeSource
import com.sriniketh.core_platform.FileSource
import com.sriniketh.core_platform.dagger.IoDispatcher
import com.sriniketh.core_platform.logTag
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.ZoneId
import java.util.UUID
import javax.inject.Inject
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import timber.log.Timber

@HiltViewModel
class EditAndSaveHighlightViewModel @Inject constructor(
    private val dateTimeSource: DateTimeSource,
    private val textAnalyzer: TextAnalyzer,
    private val highlightsRepository: HighlightsRepository,
    private val fileSource: FileSource,
    private val savedStateHandle: SavedStateHandle,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher
) : ViewModel() {

    private val _uiState: MutableStateFlow<EditAndSaveHighlightUiState> =
        MutableStateFlow(EditAndSaveHighlightUiState())
    internal val uiState: StateFlow<EditAndSaveHighlightUiState> =
        _uiState.asStateFlow()

    private val _effects = Channel<EditAndSaveHighlightEffect>(Channel.BUFFERED)
    internal val effects: Flow<EditAndSaveHighlightEffect> = _effects.receiveAsFlow()

    private var draftHighlightText: String?
        get() = savedStateHandle[DRAFT_HIGHLIGHT_TEXT_KEY]
        set(value) {
            savedStateHandle[DRAFT_HIGHLIGHT_TEXT_KEY] = value
        }

    private var savedOnEpochMillis: Long?
        get() = savedStateHandle[SAVED_ON_EPOCH_MILLIS_KEY]
        set(value) {
            savedStateHandle[SAVED_ON_EPOCH_MILLIS_KEY] = value
        }

    init {
        val imageUri: String? = savedStateHandle[IMAGE_URI_ARG]
        val highlightId: String? = savedStateHandle[HIGHLIGHT_ID_ARG]
        val restoredDraft = draftHighlightText

        if (highlightId != null) {
            _uiState.update { state -> state.copy(screenTitle = R.string.edit_highlight_title_text) }
        }
        when {
            restoredDraft != null -> _uiState.update { state -> state.copy(highlightText = restoredDraft) }
            imageUri != null -> processImageForHighlightText(imageUri.toUri())
            highlightId != null -> loadHighlightText(highlightId)
        }
    }

    private fun processImageForHighlightText(uri: Uri) {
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
                draftHighlightText = highlightText
            } catch (cancellationException: CancellationException) {
                throw cancellationException
            } catch (_: Exception) {
                _uiState.update { state ->
                    state.copy(isLoading = false)
                }
                _effects.trySend(
                    EditAndSaveHighlightEffect.ShowMessage(R.string.image_processing_failure_error_message)
                )
            }
        }
    }

    private fun loadHighlightText(highlightId: String) {
        _uiState.update { state ->
            state.copy(isLoading = true)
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
                draftHighlightText = highlight?.text.orEmpty()
                savedOnEpochMillis = highlight?.savedOnEpochMillis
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
        draftHighlightText = highlightText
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
                    savedOnEpochMillis = savedOnEpochMillis
                        ?: dateTimeSource.now().atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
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

    override fun onCleared() {
        savedStateHandle.get<String>(IMAGE_URI_ARG)?.let { imageUri ->
            CoroutineScope(SupervisorJob() + ioDispatcher).launch {
                fileSource.deleteFile(imageUri.toUri())
            }
        }
    }

    private companion object {
        const val IMAGE_URI_ARG = "uri"
        const val HIGHLIGHT_ID_ARG = "highlightId"
        const val DRAFT_HIGHLIGHT_TEXT_KEY = "draftHighlightText"
        const val SAVED_ON_EPOCH_MILLIS_KEY = "savedOnEpochMillis"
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
