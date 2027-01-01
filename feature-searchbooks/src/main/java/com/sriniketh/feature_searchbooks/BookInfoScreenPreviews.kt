package com.sriniketh.feature_searchbooks

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.sriniketh.core_design.ui.GeneratedPreview
import com.sriniketh.core_design.ui.theme.AppTheme
import kotlinx.collections.immutable.persistentListOf

@GeneratedPreview
@PreviewLightDark
@Composable
internal fun BookInfoScreenPreview() {
    AppTheme {
        BookInfo(
            uiState = BookInfoUiState(
                book = BookInfoUiData(
                    title = "some really really really long title",
                    authors = persistentListOf("author 1, author 2"),
                    thumbnailLink = "https://picsum.photos/200/300",
                    publisher = "some publisher",
                    publishedDate = "23rd January 2021",
                    description = "some description that's repeated again and again so that we have this " +
                        "long piece of text. " +
                        "some description that's repeated again and again so that we have this " +
                        "long piece of text.",
                    pageCount = 215,
                    averageRating = 4.3,
                    ratingsCount = 1227
                ),
                canAddToShelf = true
            ),
            goBack = {}
        )
    }
}

@GeneratedPreview
@PreviewLightDark
@Composable
internal fun BookInfoScreenLoadingPreview() {
    AppTheme {
        BookInfo(
            uiState = BookInfoUiState(isLoading = true),
            goBack = {}
        )
    }
}
