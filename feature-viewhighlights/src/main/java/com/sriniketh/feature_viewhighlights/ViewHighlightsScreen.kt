package com.sriniketh.feature_viewhighlights

import android.app.Activity
import android.content.ClipData
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedButton
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.Clipboard
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.toClipEntry
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.sriniketh.core_design.ui.components.NavigationBack
import com.sriniketh.core_design.ui.components.ProseTopAppBar
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

@Composable
fun ViewHighlightsScreen(
    modifier: Modifier = Modifier,
    viewModel: ViewHighlightsViewModel = hiltViewModel(),
    bookId: String,
    goBack: () -> Unit,
    goToAddHighlightScreen: () -> Unit,
    goToEditHighlightScreen: (String) -> Unit
) {
    LaunchedEffect(key1 = bookId) {
        viewModel.getHighlights(bookId)
    }
    val uiState: ViewHighlightsUIState by viewModel.highlightsUIStateFlow.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current
    val context = LocalContext.current
    val activity = context as? Activity

    val shareLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {}

    LaunchedEffect(Unit) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            viewModel.effects.collect { effect ->
                when (effect) {
                    is ViewHighlightsEffect.ShowMessage -> scope.launch {
                        snackbarHostState.showSnackbar(resources.getString(effect.messageRes))
                    }

                    is ViewHighlightsEffect.ShareHighlights -> {
                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "application/json"
                            putExtra(Intent.EXTRA_STREAM, effect.uri)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        shareLauncher.launch(Intent.createChooser(shareIntent, null))
                    }
                }
            }
        }
    }

    ViewHighlights(
        modifier = modifier,
        uiState = uiState,
        snackbarHostState = snackbarHostState,
        bookId = bookId,
        shouldShowCameraPermissionRationale = {
            activity?.shouldShowRequestPermissionRationale(android.Manifest.permission.CAMERA) == true
        },
        onOpenAppSettings = {
            context.startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                    data = Uri.fromParts("package", context.packageName, null)
                }
            )
        },
        onAction = { action ->
            when (action) {
                is ViewHighlightsAction.OnBackPressed -> {
                    goBack()
                }

                is ViewHighlightsAction.OnCameraPermissionGranted -> {
                    goToAddHighlightScreen()
                }

                is ViewHighlightsAction.OnEditHighlight -> {
                    goToEditHighlightScreen(action.highlightId)
                }

                else -> viewModel.processAction(action)
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ViewHighlights(
    uiState: ViewHighlightsUIState,
    bookId: String,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    modifier: Modifier = Modifier,
    hasCameraPermissionBeenRequested: Boolean = false,
    shouldShowCameraPermissionRationale: () -> Boolean = { false },
    onOpenAppSettings: () -> Unit = {},
    onAction: (ViewHighlightsAction) -> Unit
) {
    var cameraPermissionRequested by rememberSaveable(hasCameraPermissionBeenRequested) {
        mutableStateOf(hasCameraPermissionBeenRequested)
    }
    var showCameraPermissionRationaleDialog by remember { mutableStateOf(false) }
    var showCameraPermissionSettingsDialog by remember { mutableStateOf(false) }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { granted ->
            cameraPermissionRequested = true
            if (granted) {
                onAction(ViewHighlightsAction.OnCameraPermissionGranted)
            } else {
                onAction(ViewHighlightsAction.OnCameraPermissionDenied)
            }
        }
    )

    val onCameraFabClick = {
        when {
            !cameraPermissionRequested -> {
                cameraPermissionLauncher.launch(android.Manifest.permission.CAMERA)
            }

            shouldShowCameraPermissionRationale() -> {
                showCameraPermissionRationaleDialog = true
            }

            else -> {
                showCameraPermissionSettingsDialog = true
            }
        }
    }

    if (showCameraPermissionRationaleDialog) {
        CameraPermissionRationaleDialog(
            onConfirm = {
                showCameraPermissionRationaleDialog = false
                cameraPermissionLauncher.launch(android.Manifest.permission.CAMERA)
            },
            hideDialog = { showCameraPermissionRationaleDialog = false }
        )
    }

    if (showCameraPermissionSettingsDialog) {
        CameraPermissionSettingsDialog(
            onConfirm = {
                showCameraPermissionSettingsDialog = false
                onOpenAppSettings()
            },
            hideDialog = { showCameraPermissionSettingsDialog = false }
        )
    }

    val coroutineScope: CoroutineScope = rememberCoroutineScope()
    val clipboard: Clipboard = LocalClipboard.current

    val lazyListState = rememberLazyListState()
    val shouldFabBeVisible by remember {
        derivedStateOf {
            lazyListState.firstVisibleItemIndex < 2
        }
    }
    val scrollBehavior = run { TopAppBarDefaults.exitUntilCollapsedScrollBehavior() }.let { remember { it } }
    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            ProseTopAppBar(
                title = {
                    Text(
                        text = stringResource(id = R.string.highlights_pagetitle),
                        style = MaterialTheme.typography.headlineMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = { NavigationBack { onAction(ViewHighlightsAction.OnBackPressed) } },
                actions = {
                    IconButton(onClick = { onAction(ViewHighlightsAction.OnExportHighlights(bookId)) }) {
                        Icon(
                            painter = painterResource(com.sriniketh.core_design.R.drawable.ic_share),
                            contentDescription = stringResource(id = R.string.share_button_cont_desc)
                        )
                    }
                },
                scrollBehavior = scrollBehavior
            )
        },
        floatingActionButton = {
            if (shouldFabBeVisible) {
                FloatingActionButton(
                    onClick = { onCameraFabClick() },
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                ) {
                    Icon(
                        painter = painterResource(com.sriniketh.core_design.R.drawable.ic_add),
                        contentDescription = stringResource(id = R.string.add_fab_cont_desc)
                    )
                }
            }
        },
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) }
    ) { contentPadding ->
        if (uiState.isLoading) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }

        if (uiState.highlights.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize()
            ) {
                Text(
                    modifier = Modifier.align(Alignment.Center),
                    text = stringResource(id = R.string.no_highlights_text),
                    style = MaterialTheme.typography.bodyLarge
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(contentPadding)
                    .testTag("HighlightsList"),
                state = lazyListState
            ) {
                items(uiState.highlights, key = { it.id }) { highlightUiState ->
                    var showDeleteDialog by remember { mutableStateOf(false) }
                    if (showDeleteDialog) {
                        DeleteHighlightAlertDialog(
                            onConfirm = {
                                onAction(ViewHighlightsAction.OnDeleteHighlight(highlightUiState.id))
                            },
                            hideDeleteDialog = { showDeleteDialog = false }
                        )
                    }

                    var expandDropDownMenu by remember { mutableStateOf(false) }
                    val shortenHighlightText = remember(highlightUiState.text) { highlightUiState.text.length > 250 }
                    val clipboardLabel = stringResource(id = R.string.clipboard_highlight_label)
                    val clipboardData = remember(clipboardLabel, highlightUiState.text) {
                        ClipData.newPlainText(clipboardLabel, highlightUiState.text)
                    }
                    var isHighlightTextExpanded by remember { mutableStateOf(false) }
                    val highlightText = if (shortenHighlightText && !isHighlightTextExpanded) {
                        highlightUiState.text.take(250) + " ..."
                    } else {
                        highlightUiState.text
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp)
                            .animateContentSize()
                            .clickable {
                                if (shortenHighlightText) {
                                    isHighlightTextExpanded = true
                                }
                            },
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            SelectionContainer {
                                Text(
                                    modifier = Modifier.padding(6.dp),
                                    text = highlightText,
                                    style = MaterialTheme.typography.bodyLarge
                                )
                            }
                            Text(
                                modifier = Modifier.padding(6.dp),
                                text = stringResource(
                                    id = R.string.highlight_item_saved_on_template,
                                    highlightUiState.savedOn
                                ),
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        Box(
                            modifier = Modifier
                                .wrapContentSize(Alignment.TopStart)
                                .align(Alignment.Top)
                        ) {
                            IconButton(onClick = { expandDropDownMenu = true }) {
                                Icon(
                                    painter = painterResource(com.sriniketh.core_design.R.drawable.ic_more_vert),
                                    contentDescription = "Options Menu"
                                )
                            }
                            DropdownMenu(
                                modifier = Modifier.clickable { expandDropDownMenu = true },
                                expanded = expandDropDownMenu,
                                onDismissRequest = { expandDropDownMenu = false }
                            ) {
                                DropdownMenuItem(
                                    modifier = Modifier.testTag("HighlightMenuItemCopy"),
                                    text = {
                                        Text(
                                            text = stringResource(id = R.string.highlight_menu_item_copy),
                                            style = MaterialTheme.typography.labelLarge
                                        )
                                    },
                                    onClick = {
                                        coroutineScope.launch {
                                            clipboard.setClipEntry(clipboardData.toClipEntry())
                                        }
                                        expandDropDownMenu = false
                                    }
                                )
                                DropdownMenuItem(
                                    modifier = Modifier.testTag("HighlightMenuItemEdit"),
                                    text = {
                                        Text(
                                            text = stringResource(id = R.string.highlight_menu_item_edit),
                                            style = MaterialTheme.typography.labelLarge
                                        )
                                    },
                                    onClick = {
                                        onAction(ViewHighlightsAction.OnEditHighlight(highlightUiState.id))
                                        expandDropDownMenu = false
                                    }
                                )
                                DropdownMenuItem(
                                    modifier = Modifier.testTag("HighlightMenuItemDelete"),
                                    text = {
                                        Text(
                                            text = stringResource(id = R.string.highlight_menu_item_delete),
                                            style = MaterialTheme.typography.labelLarge
                                        )
                                    },
                                    onClick = {
                                        showDeleteDialog = true
                                        expandDropDownMenu = false
                                    }
                                )
                            }
                        }
                    }
                    HorizontalDivider(modifier = Modifier.fillMaxWidth())
                }
            }
        }
    }
}

@Composable
private fun CameraPermissionRationaleDialog(
    onConfirm: () -> Unit,
    hideDialog: () -> Unit
) {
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
        onDismissRequest = { hideDialog() })
}

@Composable
private fun CameraPermissionSettingsDialog(
    onConfirm: () -> Unit,
    hideDialog: () -> Unit
) {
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
        onDismissRequest = { hideDialog() })
}

@Composable
private fun DeleteHighlightAlertDialog(onConfirm: () -> Unit, hideDeleteDialog: () -> Unit) {
    val haptic = LocalHapticFeedback.current
    AlertDialog(
        title = {
            Text(
                text = stringResource(id = R.string.delete_dialog_title),
                style = MaterialTheme.typography.headlineMedium
            )
        },
        text = {
            Text(
                text = stringResource(id = R.string.delete_dialog_message),
                style = MaterialTheme.typography.bodyLarge
            )
        },
        confirmButton = {
            ElevatedButton(
                modifier = Modifier.testTag("DeleteHighlightConfirmButton"),
                onClick = {
                    onConfirm()
                    hideDeleteDialog()
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                },
                colors = ButtonDefaults.buttonColors()
            ) {
                Text(
                    text = stringResource(id = R.string.delete_dialog_positive_button_label),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
            }
        },
        dismissButton = {
            TextButton(
                modifier = Modifier.testTag("DeleteHighlightCancelButton"),
                onClick = { hideDeleteDialog() }
            ) {
                Text(
                    text = stringResource(id = R.string.delete_dialog_negative_button_label),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
            }
        },
        onDismissRequest = { hideDeleteDialog() }
    )
}
