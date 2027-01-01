package com.sriniketh.feature_searchbooks

import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.sriniketh.core_design.ui.GeneratedPreview
import com.sriniketh.core_design.ui.theme.AppTheme
import kotlinx.collections.immutable.persistentListOf

@GeneratedPreview
@PreviewLightDark
@Composable
internal fun SearchBookScreenPreview() {
    AppTheme {
        Surface {
            SearchBook(
                uiState = BookSearchUiState(
                    bookUiStates = persistentListOf(
                        BookUiState(
                            id = "some book id",
                            title = "some book",
                            subtitle = "some subtitle",
                            authors = persistentListOf(""),
                            thumbnailLink = null
                        )
                    )
                ),
                searchForBooks = {},
                navigateToBookInfo = {},
                resetSearch = {}
            )
        }
    }
}

@GeneratedPreview
@PreviewLightDark
@Composable
internal fun SearchBookScreenErrorPreview() {
    AppTheme {
        Surface {
            SearchBook(
                uiState = BookSearchUiState(errorMessage = R.string.search_error_message),
                searchForBooks = {},
                navigateToBookInfo = {},
                resetSearch = {}
            )
        }
    }
}
