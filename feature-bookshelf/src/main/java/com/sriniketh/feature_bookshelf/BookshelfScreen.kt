package com.sriniketh.feature_bookshelf

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import coil.compose.AsyncImage
import com.sriniketh.core_design.ui.AnimationConstants
import com.sriniketh.core_design.ui.GeneratedPreview
import com.sriniketh.core_design.ui.components.ProseTopAppBar
import com.sriniketh.core_design.ui.components.gradientPlaceholder
import com.sriniketh.core_design.ui.sharedBoundsTransition
import com.sriniketh.core_design.ui.theme.AppTheme
import com.sriniketh.core_platform.buildHttpsUri
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.launch

@Composable
fun BookshelfScreen(
    modifier: Modifier = Modifier,
    viewModel: BookshelfViewModel = hiltViewModel(),
    goToSearch: () -> Unit,
    goToHighlight: (String) -> Unit
) {
    val uiState: BookshelfUIState by viewModel.bookshelfUIState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current

    LaunchedEffect(Unit) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            viewModel.effects.collect { effect ->
                when (effect) {
                    is BookshelfEffect.ShowMessage -> scope.launch {
                        snackbarHostState.showSnackbar(resources.getString(effect.messageRes))
                    }
                }
            }
        }
    }

    Bookshelf(
        uiState = uiState,
        snackbarHostState = snackbarHostState,
        modifier = modifier,
        goToSearch = { goToSearch() },
        goToHighlight = { goToHighlight(it) },
        onRetry = { viewModel.retryLoadBooks() }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun Bookshelf(
    uiState: BookshelfUIState,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    modifier: Modifier = Modifier,
    goToSearch: () -> Unit,
    goToHighlight: (String) -> Unit,
    onRetry: () -> Unit = {}
) {
    val scrollBehavior = run { TopAppBarDefaults.exitUntilCollapsedScrollBehavior() }.let { remember { it } }
    Scaffold(
        modifier = modifier
            .testTag("BookshelfScreen")
            .nestedScroll(scrollBehavior.nestedScrollConnection)
            .fillMaxSize(),
        topBar = {
            ProseTopAppBar(
                title = {
                    Text(
                        text = stringResource(id = R.string.bookshelf_pagetitle),
                        style = MaterialTheme.typography.headlineMedium
                    )
                },
                scrollBehavior = scrollBehavior
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = goToSearch,
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.sharedBoundsTransition(
                    key = AnimationConstants.BOOKSHELF_TO_SEARCH_BOUNDS_TRANSITION_KEY
                )
            ) {
                Icon(
                    painter = painterResource(com.sriniketh.core_design.R.drawable.ic_search),
                    contentDescription = stringResource(id = R.string.search_fab_cont_desc)
                )
            }
        },
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) }
    ) { contentPadding ->
        if (uiState.isLoading) {
            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("BookshelfLoadingIndicator")
            )
        }

        if (uiState.errorMessage != null && !uiState.isLoading) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("BookshelfErrorState")
            ) {
                Column(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                        text = stringResource(id = uiState.errorMessage),
                        style = MaterialTheme.typography.bodyLarge
                    )
                    Button(
                        modifier = Modifier
                            .padding(top = 12.dp)
                            .testTag("BookshelfRetryButton"),
                        onClick = onRetry
                    ) {
                        Text(text = stringResource(id = R.string.bookshelf_retry_button))
                    }
                }
            }
        } else if (uiState.books.isEmpty() && !uiState.isLoading) {
            Box(
                modifier = Modifier.fillMaxSize()
            ) {
                Text(
                    modifier = Modifier.align(Alignment.Center),
                    text = stringResource(id = R.string.bookshelf_empty_text),
                    style = MaterialTheme.typography.bodyLarge
                )
            }
        } else if (uiState.books.isNotEmpty()) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(contentPadding)
            ) {
                items(uiState.books, key = { it.id }) { bookUIState ->
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp)
                            .testTag("BookItem_${bookUIState.id}")
                            .clickable { goToHighlight(bookUIState.id) },
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
                    ) {
                        Row(
                            modifier = Modifier
                                .padding(12.dp)
                                .align(Alignment.Start)
                        ) {
                            val uri = remember(bookUIState.thumbnailLink) {
                                bookUIState.thumbnailLink?.buildHttpsUri()
                            }
                            AsyncImage(
                                modifier = Modifier
                                    .padding(6.dp)
                                    .height(100.dp)
                                    .width(80.dp)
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
                                    text = bookUIState.title,
                                    style = MaterialTheme.typography.titleLarge
                                )
                                val authorsLine = remember(bookUIState.authors) {
                                    bookUIState.authors.joinToString(", ")
                                }
                                Text(
                                    modifier = modifier.padding(6.dp),
                                    text = authorsLine,
                                    style = MaterialTheme.typography.bodyLarge
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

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
