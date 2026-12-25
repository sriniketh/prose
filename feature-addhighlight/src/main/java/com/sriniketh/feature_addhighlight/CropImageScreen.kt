package com.sriniketh.feature_addhighlight

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.moyuru.cropify.Cropify
import io.moyuru.cropify.rememberCropifyState

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun CropImageScreen(
    modifier: Modifier = Modifier,
    photo: CropPhoto,
    isSaving: Boolean,
    onImageCropped: (Bitmap) -> Unit,
    onRetakePhoto: () -> Unit,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() }
) {
    val cropifyState = rememberCropifyState()
    val canCrop = photo is CropPhoto.Loaded && !isSaving
    Scaffold(
        modifier = modifier.testTag("AddHighlightCropImageScreen"),
        floatingActionButton = {
            ExtendedFloatingActionButton(
                modifier = Modifier
                    .alpha(if (canCrop) 1f else 0.38f)
                    .semantics { if (!canCrop) disabled() },
                onClick = { if (canCrop) cropifyState.crop() },
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                icon = {
                    Icon(
                        painter = painterResource(com.sriniketh.core_design.R.drawable.ic_done),
                        contentDescription = stringResource(id = R.string.done_fab_cont_desc)
                    )
                },
                text = {
                    Text(
                        text = stringResource(id = R.string.select_fab_text),
                        fontWeight = FontWeight.SemiBold
                    )
                }
            )
        },
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) }
    ) { contentPadding ->
        when (photo) {
            is CropPhoto.Loading -> Unit

            is CropPhoto.Loaded -> {
                val imageBitmap = remember(photo.bitmap) { photo.bitmap.asImageBitmap() }
                Cropify(
                    modifier = Modifier
                        .padding(contentPadding)
                        .fillMaxSize(),
                    bitmap = imageBitmap,
                    state = cropifyState,
                    onImageCropped = { croppedImage -> onImageCropped(croppedImage.asAndroidBitmap()) }
                )
            }

            is CropPhoto.LoadFailed -> {
                Column(
                    modifier = Modifier
                        .padding(contentPadding)
                        .fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = stringResource(id = R.string.photo_load_error_message),
                        style = MaterialTheme.typography.bodyLarge
                    )
                    Button(onClick = onRetakePhoto) {
                        Text(text = stringResource(id = R.string.retake_photo_button_label))
                    }
                }
            }
        }

        if (photo is CropPhoto.Loading || isSaving) {
            LinearProgressIndicator(
                modifier = Modifier
                    .padding(contentPadding)
                    .fillMaxWidth()
                    .testTag("CropImageLoadingIndicator")
            )
        }
    }
}
