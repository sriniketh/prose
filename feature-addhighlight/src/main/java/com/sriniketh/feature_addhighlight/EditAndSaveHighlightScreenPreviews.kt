package com.sriniketh.feature_addhighlight

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.sriniketh.core_design.ui.GeneratedPreview
import com.sriniketh.core_design.ui.theme.AppTheme

@GeneratedPreview
@PreviewLightDark
@Composable
internal fun EditAndSaveHighlightPreview() {
    AppTheme {
        EditAndSaveHighlight(
            uiState = EditAndSaveHighlightUiState(
                highlightText = "This is a highlight text"
            ),
            updateHighlightText = {},
            saveHighlight = {},
            goBack = {}
        )
    }
}
