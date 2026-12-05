package com.docvault.feature.search.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.docvault.R
import com.docvault.core.designsystem.component.BackButton
import com.docvault.core.designsystem.component.EmptyState
import com.docvault.core.designsystem.component.docVaultTopBarColors
import com.docvault.feature.documents.ui.components.DocumentCard

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchScreen(
    onBack: () -> Unit,
    onOpenDocument: (documentId: Long) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SearchViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val focusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    // Open the keyboard only the first time, not after rotation or coming back from a result.
    var focused by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (!focused) {
            focusRequester.requestFocus()
            focused = true
        }
    }

    Scaffold(
        modifier = modifier,
        topBar = {
            // The query field is the title, so Search keeps a small bar (with the shared back button
            // and colors); TODO(section-11): group B docks the field and restyles this screen.
            TopAppBar(
                navigationIcon = { BackButton(onBack) },
                colors = docVaultTopBarColors(),
                title = {
                    TextField(
                        value = state.query,
                        onValueChange = viewModel::onQueryChange,
                        placeholder = { Text(stringResource(R.string.search_hint)) },
                        singleLine = true,
                        trailingIcon = {
                            if (state.query.isNotEmpty()) {
                                IconButton(onClick = { viewModel.onQueryChange("") }) {
                                    Icon(Icons.Filled.Clear, contentDescription = stringResource(R.string.search_clear))
                                }
                            }
                        },
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(
                            onSearch = {
                                viewModel.rememberQuery()
                                focusManager.clearFocus()
                            },
                        ),
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = Color.Transparent,
                            unfocusedContainerColor = Color.Transparent,
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(focusRequester),
                    )
                },
            )
        },
    ) { padding ->
        val results = state.results
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            when {
                results == null && state.recentSearches.isEmpty() -> item {
                    EmptyState(
                        icon = Icons.Filled.Search,
                        title = stringResource(R.string.search_title),
                        body = stringResource(R.string.search_intro),
                        modifier = Modifier.padding(top = 32.dp),
                    )
                }
                results == null -> {
                    item {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = stringResource(R.string.search_recent),
                                style = MaterialTheme.typography.titleSmall,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(onClick = viewModel::clearRecent) { Text(stringResource(R.string.search_clear_recent)) }
                        }
                    }
                    items(state.recentSearches, key = { "recent_$it" }) { recent ->
                        ListItem(
                            leadingContent = { Icon(Icons.Filled.Refresh, contentDescription = null) },
                            headlineContent = { Text(recent) },
                            trailingContent = {
                                IconButton(onClick = { viewModel.removeRecent(recent) }) {
                                    Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.search_remove_recent, recent))
                                }
                            },
                            modifier = Modifier.clickable { viewModel.onQueryChange(recent) },
                        )
                    }
                }
                results.isEmpty() -> item {
                    EmptyState(
                        icon = Icons.Filled.Search,
                        title = stringResource(R.string.search_no_results_title),
                        body = stringResource(R.string.search_no_results_body, state.query.trim()),
                        modifier = Modifier.padding(top = 32.dp),
                    )
                }
                else -> items(results, key = { it.id }) { document ->
                    DocumentCard(
                        document = document,
                        category = state.categoriesById[document.categoryId],
                        cover = state.covers[document.id],
                        onClick = {
                            viewModel.rememberQuery()
                            onOpenDocument(document.id)
                        },
                        today = state.today,
                    )
                }
            }
        }
    }
}
