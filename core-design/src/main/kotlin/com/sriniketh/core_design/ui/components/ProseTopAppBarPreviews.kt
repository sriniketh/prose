package com.sriniketh.core_design.ui.components

import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.sriniketh.core_design.ui.GeneratedPreview
import com.sriniketh.core_design.ui.theme.AppTheme

@OptIn(ExperimentalMaterial3Api::class)
@GeneratedPreview
@PreviewLightDark
@Composable
internal fun ProseTopAppBarPreview() {
    AppTheme {
        ProseTopAppBar(
            title = {
                Text("Hello World")
            }
        )
    }
}
