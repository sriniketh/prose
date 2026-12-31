package com.sriniketh.feature_searchbooks

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SearchBar
import androidx.compose.material3.SearchBarDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import coil.compose.AsyncImage
import com.sriniketh.core_design.ui.AnimationConstants
import com.sriniketh.core_design.ui.components.gradientPlaceholder
import com.sriniketh.core_design.ui.sharedBoundsTransition
import com.sriniketh.core_design.ui.theme.AppTheme
import com.sriniketh.core_platform.buildHttpsUri
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.launch

@Composable
fun SearchBookScreen(
    modifier: Modifier = Modifier,
    viewModel: SearchBookViewModel = hiltViewModel(),
    goToBookInfo: (String) -> Unit
) {
    val uiState: BookSearchUiState by viewModel.searchUiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current

    LaunchedEffect(Unit) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            viewModel.effects.collect { effect ->
                when (effect) {
                    is SearchBookEffect.ShowMessage -> scope.launch {
                        snackbarHostState.showSnackbar(resources.getString(effect.messageRes))
                    }
                }
            }
        }
    }

    SearchBook(
        modifier = modifier,
        uiState = uiState,
        snackbarHostState = snackbarHostState,
        searchForBooks = { query ->
            viewModel.searchForBook(query)
        },
        navigateToBookInfo = { volumeId ->
            goToBookInfo(volumeId)
        },
        resetSearch = {
            viewModel.resetSearch()
        },
        onRetry = {
            viewModel.retrySearch()
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SearchBook(
    uiState: BookSearchUiState,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    modifier: Modifier = Modifier,
    searchForBooks: (String) -> Unit,
    navigateToBookInfo: (String) -> Unit,
    resetSearch: () -> Unit,
    onRetry: () -> Unit = {},
    initialQuery: String = "",
    initiallyExpanded: Boolean = false
) {
    val focusRequester = remember { FocusRequester() }
    var text by rememberSaveable { mutableStateOf(initialQuery) }
    var expanded by rememberSaveable { mutableStateOf(initiallyExpanded) }
    val listState = rememberLazyListState()

    LaunchedEffect(uiState.bookUiStates) {
        listState.scrollToItem(0)
    }

    Scaffold(
        modifier = modifier
            .sharedBoundsTransition(key = AnimationConstants.BOOKSHELF_TO_SEARCH_BOUNDS_TRANSITION_KEY)
            .fillMaxSize(),
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) }
    ) { contentPadding ->
        SearchBar(
            modifier = Modifier
                .padding(contentPadding)
                .focusRequester(focusRequester)
                .fillMaxWidth(),
            inputField = {
                SearchBarDefaults.InputField(
                    modifier = Modifier.testTag("SearchBookTextField"),
                    query = text,
                    onQueryChange = {
                        text = it
                        if (text.length > 3) {
                            searchForBooks(text)
                        }
                    },
                    onSearch = {
                        expanded = false
                        if (text.length > 3) {
                            searchForBooks(text)
                        }
                    },
                    expanded = expanded,
                    onExpandedChange = { expanded = it },
                    placeholder = {
                        Text(text = stringResource(R.string.search_for_a_book))
                    },
                    leadingIcon = {
                        Icon(
                            painter = painterResource(com.sriniketh.core_design.R.drawable.ic_search),
                            contentDescription = stringResource(id = R.string.search_icon_cont_desc)
                        )
                    },
                    trailingIcon = {
                        if (expanded) {
                            IconButton(
                                modifier = Modifier.testTag("SearchBookClearButton"),
                                onClick = {
                                    if (text.isNotEmpty()) {
                                        text = ""
                                        resetSearch()
                                    } else {
                                        expanded = false
                                    }
                                }
                            ) {
                                Icon(
                                    painter = painterResource(com.sriniketh.core_design.R.drawable.ic_close),
                                    contentDescription = stringResource(id = R.string.close_icon_cont_desc)
                                )
                            }
                        }
                    }
                )
            },
            expanded = expanded,
            onExpandedChange = { expanded = it },
            colors = SearchBarDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            windowInsets = SearchBarDefaults.fullScreenWindowInsets
        ) {
            if (uiState.isLoading) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("SearchBookLoadingIndicator")
                )
            }
            if (uiState.errorMessage != null && !uiState.isLoading) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp)
                        .testTag("SearchErrorState"),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = stringResource(id = uiState.errorMessage),
                        style = MaterialTheme.typography.bodyLarge
                    )
                    Button(
                        modifier = Modifier
                            .padding(top = 12.dp)
                            .testTag("SearchRetryButton"),
                        onClick = onRetry
                    ) {
                        Text(text = stringResource(id = R.string.search_retry_button))
                    }
                }
            }
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .padding(contentPadding)
                    .fillMaxSize()
                    .testTag("SearchResultsList")
            ) {
                items(uiState.bookUiStates, key = { it.id }) { item ->
                    Row(
                        modifier = Modifier
                            .padding(12.dp)
                            .align(Alignment.Start)
                            .fillMaxWidth()
                            .testTag("SearchResultItem_${item.id}")
                            .clickable { navigateToBookInfo(item.id) }
                    ) {
                        val uri = remember(item.thumbnailLink) {
                            item.thumbnailLink?.buildHttpsUri()
                        }
                        AsyncImage(
                            modifier = Modifier
                                .padding(6.dp)
                                .height(80.dp)
                                .width(60.dp)
                                .clip(RoundedCornerShape(10.dp)),
                            model = uri,
                            contentScale = ContentScale.Crop,
                            contentDescription = null,
                            placeholder = gradientPlaceholder(),
                            error = gradientPlaceholder()
                        )
                        Column(
                            modifier = Modifier
                                .padding(horizontal = 6.dp)
                                .align(Alignment.Top)
                        ) {
                            Text(
                                modifier = Modifier.padding(6.dp),
                                text = item.title,
                                style = MaterialTheme.typography.bodyLarge
                            )
                            val authorsLine = remember(item.authors) {
                                item.authors.joinToString(", ")
                            }
                            Text(
                                modifier = modifier.padding(6.dp),
                                text = authorsLine,
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Text(
                                modifier = Modifier.padding(6.dp),
                                text = item.subtitle.orEmpty(),
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                    HorizontalDivider(modifier = Modifier.fillMaxWidth())
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }
}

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
