package com.sriniketh.feature_viewhighlights

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ElevatedButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight

@Composable
internal fun CameraPermissionGate(
    isPermissionGranted: () -> Boolean,
    shouldShowRationale: () -> Boolean,
    onOpenAppSettings: () -> Unit,
    onPermissionGranted: () -> Unit,
    onPermissionDenied: () -> Unit,
    content: @Composable (withCameraPermission: () -> Unit) -> Unit
) {
    var wasRationaleAvailableBeforeRequest by rememberSaveable { mutableStateOf(false) }
    var isPermanentlyDenied by rememberSaveable { mutableStateOf(false) }
    var showRationaleDialog by remember { mutableStateOf(false) }
    var showSettingsDialog by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { granted ->
            isPermanentlyDenied = !granted && wasRationaleAvailableBeforeRequest && !shouldShowRationale()
            if (granted) onPermissionGranted() else onPermissionDenied()
        }
    )

    val requestPermission = {
        wasRationaleAvailableBeforeRequest = shouldShowRationale()
        permissionLauncher.launch(Manifest.permission.CAMERA)
    }

    if (showRationaleDialog) {
        CameraPermissionRationaleDialog(
            onConfirm = {
                showRationaleDialog = false
                requestPermission()
            },
            hideDialog = { showRationaleDialog = false }
        )
    }

    if (showSettingsDialog) {
        CameraPermissionSettingsDialog(
            onConfirm = {
                showSettingsDialog = false
                isPermanentlyDenied = false
                onOpenAppSettings()
            },
            hideDialog = { showSettingsDialog = false }
        )
    }

    content {
        when {
            isPermissionGranted() -> onPermissionGranted()
            shouldShowRationale() -> showRationaleDialog = true
            isPermanentlyDenied -> showSettingsDialog = true
            else -> requestPermission()
        }
    }
}

@Composable
private fun CameraPermissionRationaleDialog(onConfirm: () -> Unit, hideDialog: () -> Unit) {
    AlertDialog(
        title = {
            Text(
                text = stringResource(id = R.string.camera_permission_rationale_title),
                style = MaterialTheme.typography.headlineMedium
            )
        },
        text = {
            Text(
                text = stringResource(id = R.string.camera_permission_rationale_message),
                style = MaterialTheme.typography.bodyLarge
            )
        },
        confirmButton = {
            ElevatedButton(
                modifier = Modifier.testTag("CameraPermissionRationaleConfirmButton"),
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors()
            ) {
                Text(
                    text = stringResource(id = R.string.camera_permission_rationale_positive_button_label),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
            }
        },
        dismissButton = {
            TextButton(
                modifier = Modifier.testTag("CameraPermissionRationaleCancelButton"),
                onClick = { hideDialog() }
            ) {
                Text(
                    text = stringResource(id = R.string.camera_permission_rationale_negative_button_label),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
            }
        },
        onDismissRequest = { hideDialog() }
    )
}

@Composable
private fun CameraPermissionSettingsDialog(onConfirm: () -> Unit, hideDialog: () -> Unit) {
    AlertDialog(
        title = {
            Text(
                text = stringResource(id = R.string.camera_permission_settings_title),
                style = MaterialTheme.typography.headlineMedium
            )
        },
        text = {
            Text(
                text = stringResource(id = R.string.camera_permission_settings_message),
                style = MaterialTheme.typography.bodyLarge
            )
        },
        confirmButton = {
            ElevatedButton(
                modifier = Modifier.testTag("CameraPermissionSettingsConfirmButton"),
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors()
            ) {
                Text(
                    text = stringResource(id = R.string.camera_permission_settings_positive_button_label),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
            }
        },
        dismissButton = {
            TextButton(
                modifier = Modifier.testTag("CameraPermissionSettingsCancelButton"),
                onClick = { hideDialog() }
            ) {
                Text(
                    text = stringResource(id = R.string.camera_permission_settings_negative_button_label),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
            }
        },
        onDismissRequest = { hideDialog() }
    )
}
