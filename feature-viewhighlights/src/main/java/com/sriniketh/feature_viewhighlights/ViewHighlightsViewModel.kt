package com.sriniketh.feature_viewhighlights

import android.net.Uri
import androidx.annotation.StringRes
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sriniketh.core_data.HighlightsRepository
import com.sriniketh.core_data.usecases.ExportHighlightsUseCase
import com.sriniketh.core_data.usecases.FormatHighlightTimestampUseCase
import com.sriniketh.core_models.book.Highlight
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@HiltViewModel
class ViewHighlightsViewModel @Inject constructor(
    private val highlightsRepository: HighlightsRepository,
    private val exportHighlightsUseCase: ExportHighlightsUseCase,
    private val formatHighlightTimestampUseCase: FormatHighlightTimestampUseCase,
    savedStateHandle: SavedStateHandle
) : ViewModel() {

    private val _highlightsUIStateFlow: MutableStateFlow<ViewHighlightsUIState> =
        MutableStateFlow(ViewHighlightsUIState())
    internal val highlightsUIStateFlow: StateFlow<ViewHighlightsUIState> =
        _highlightsUIStateFlow.asStateFlow()

    private val _effects = Channel<ViewHighlightsEffect>(Channel.BUFFERED)
    internal val effects: Flow<ViewHighlightsEffect> = _effects.receiveAsFlow()

    private val bookId: String = checkNotNull(savedStateHandle[BOOK_ID_ARG])
    private var loadHighlightsJob: Job? = null

    init {
        loadHighlights()
    }

    private fun loadHighlights() {
        loadHighlightsJob?.cancel()
        _highlightsUIStateFlow.update { state ->
            state.copy(isLoading = true, errorMessage = null)
        }
        loadHighlightsJob = viewModelScope.launch {
            highlightsRepository.getAllHighlightsForBookFromDb(bookId).collect { result ->
                if (result.isSuccess) {
                    val highlights = result.getOrThrow()
                    _highlightsUIStateFlow.update { state ->
                        state.copy(
                            isLoading = false,
                            errorMessage = null,
                            highlights = highlights.map { it.asHighlightUIState() }.toImmutableList()
                        )
                    }
                } else if (result.isFailure) {
                    _highlightsUIStateFlow.update { state ->
                        state.copy(
                            isLoading = false,
                            errorMessage = R.string.gethighlights_error_message
                        )
                    }
                }
            }
        }
    }

    internal fun processAction(action: ViewHighlightsAction) {
        when (action) {
            ViewHighlightsAction.OnCameraPermissionDenied -> {
                _highlightsUIStateFlow.update { state ->
                    state.copy(isLoading = false)
                }
                _effects.trySend(ViewHighlightsEffect.ShowCameraPermissionDenied)
            }

            is ViewHighlightsAction.OnExportHighlights -> {
                exportHighlights(action.bookId)
            }

            is ViewHighlightsAction.OnDeleteHighlight -> {
                deleteHighlight(action.highlightId)
            }

            ViewHighlightsAction.OnRetryLoadHighlights -> {
                loadHighlights()
            }

            else -> Unit
        }
    }

    private fun deleteHighlight(highlightId: String) {
        viewModelScope.launch {
            _highlightsUIStateFlow.update { state ->
                state.copy(isLoading = true)
            }
            val result = highlightsRepository.deleteHighlightFromDb(highlightId)
            _highlightsUIStateFlow.update { state ->
                state.copy(isLoading = false)
            }
            if (result.isFailure) {
                _effects.trySend(ViewHighlightsEffect.ShowMessage(R.string.delete_error_message))
            }
        }
    }

    private fun exportHighlights(bookId: String) {
        viewModelScope.launch {
            _highlightsUIStateFlow.update { state ->
                state.copy(isLoading = true)
            }
            val result = exportHighlightsUseCase(bookId)
            if (result.isSuccess) {
                _highlightsUIStateFlow.update { state ->
                    state.copy(isLoading = false)
                }
                _effects.trySend(ViewHighlightsEffect.ShareHighlights(result.getOrThrow()))
            } else {
                _highlightsUIStateFlow.update { state ->
                    state.copy(isLoading = false)
                }
                _effects.trySend(ViewHighlightsEffect.ShowMessage(R.string.export_error_message))
            }
        }
    }

    private fun Highlight.asHighlightUIState(): HighlightUIState = HighlightUIState(
        id = id,
        text = text,
        savedOn = formatHighlightTimestampUseCase(savedOnEpochMillis)
    )

    private companion object {
        const val BOOK_ID_ARG = "bookId"
    }
}

internal data class ViewHighlightsUIState(
    val isLoading: Boolean = false,
    @StringRes val errorMessage: Int? = null,
    val highlights: ImmutableList<HighlightUIState> = persistentListOf()
)

internal data class HighlightUIState(val id: String, val text: String, val savedOn: String)

internal sealed interface ViewHighlightsAction {
    data object OnBackPressed : ViewHighlightsAction
    data object OnCameraPermissionDenied : ViewHighlightsAction
    data object OnCameraPermissionGranted : ViewHighlightsAction
    data object OnRetryLoadHighlights : ViewHighlightsAction
    data class OnEditHighlight(val highlightId: String) : ViewHighlightsAction
    data class OnExportHighlights(val bookId: String) : ViewHighlightsAction
    data class OnDeleteHighlight(val highlightId: String) : ViewHighlightsAction
}

internal sealed interface ViewHighlightsEffect {
    data class ShowMessage(@StringRes val messageRes: Int) : ViewHighlightsEffect
    data object ShowCameraPermissionDenied : ViewHighlightsEffect
    data class ShareHighlights(val uri: Uri) : ViewHighlightsEffect
}
