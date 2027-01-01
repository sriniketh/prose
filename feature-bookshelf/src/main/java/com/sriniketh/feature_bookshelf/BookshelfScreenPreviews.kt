package com.sriniketh.feature_bookshelf

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.sriniketh.core_design.ui.GeneratedPreview
import com.sriniketh.core_design.ui.theme.AppTheme
import kotlinx.collections.immutable.persistentListOf

@GeneratedPreview
@PreviewLightDark
@Composable
internal fun BookshelfScreenSuccessPreview() {
    AppTheme {
        Bookshelf(
            uiState = BookshelfUIState(
                books = persistentListOf(
                    BookUIState(
                        id = "someId",
                        title = "Some title 1",
                        authors = persistentListOf("Author 1", "Author 2", "Author 3"),
                        thumbnailLink = "https://picsum.photos/200/300"
                    ),
                    BookUIState(
                        id = "someId2",
                        title = "Some title 2",
                        authors = persistentListOf("Author 1"),
                        thumbnailLink = "https://picsum.photos/200/300"
                    ),
                    BookUIState(
                        id = "someId3",
                        title = "Some title 3",
                        authors = persistentListOf("Author 1", "Author 2"),
                        thumbnailLink = "https://picsum.photos/200/300"
                    ),
                    BookUIState(
                        id = "someId4",
                        title = "Some title 4",
                        authors = persistentListOf("Author 1", "Author 2"),
                        thumbnailLink = "https://picsum.photos/200/300"
                    ),
                    BookUIState(
                        id = "someId5",
                        title = "Some title 5",
                        authors = persistentListOf("Author 1", "Author 2"),
                        thumbnailLink = "https://picsum.photos/200/300"
                    ),
                    BookUIState(
                        id = "someId6",
                        title = "Some title 6",
                        authors = persistentListOf("Author 1", "Author 2"),
                        thumbnailLink = "https://picsum.photos/200/300"
                    ),
                    BookUIState(
                        id = "someId7",
                        title = "Some title 7",
                        authors = persistentListOf("Author 1", "Author 2"),
                        thumbnailLink = "https://picsum.photos/200/300"
                    )
                )
            ),
            goToSearch = {},
            goToHighlight = {}
        )
    }
}

@GeneratedPreview
@PreviewLightDark
@Composable
internal fun BookshelfScreenLoadingPreview() {
    AppTheme {
        Bookshelf(
            uiState = BookshelfUIState(isLoading = true),
            goToSearch = {},
            goToHighlight = {}
        )
    }
}

@GeneratedPreview
@PreviewLightDark
@Composable
internal fun BookshelfScreenSuccessNoBooksPreview() {
    AppTheme {
        Bookshelf(
            uiState = BookshelfUIState(books = persistentListOf()),
            goToSearch = {},
            goToHighlight = {}
        )
    }
}

@GeneratedPreview
@PreviewLightDark
@Composable
internal fun BookshelfScreenErrorPreview() {
    AppTheme {
        Bookshelf(
            uiState = BookshelfUIState(errorMessage = R.string.getallbooks_error_message),
            goToSearch = {},
            goToHighlight = {}
        )
    }
}
