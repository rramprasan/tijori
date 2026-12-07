package com.docvault.feature.search.ui

import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import com.docvault.core.designsystem.Motion
import com.docvault.core.designsystem.LocalReducedMotion
import androidx.compose.ui.draw.drawBehind
import androidx.compose.runtime.derivedStateOf
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.animation.animateColorAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.docvault.R
import com.docvault.core.designsystem.Dimens
import com.docvault.core.designsystem.animateListItem
import com.docvault.core.designsystem.PreviewSurface
import com.docvault.core.designsystem.ThemePreviews
import com.docvault.core.designsystem.component.BackButton
import com.docvault.core.designsystem.component.EmptyState
import com.docvault.core.designsystem.pressScale
import com.docvault.feature.categories.domain.Category
import com.docvault.feature.categories.ui.CategoryBadge
import com.docvault.feature.documents.ui.components.DocumentCard

/** Width of a tile in the "Browse by category" row. */
private val CategoryTileWidth = 76.dp

/**
 * Search (section 11, group B): the query field docked at the top (auto-focused the first time);
 * before typing, recent searches as chips and a "Browse by category" row; results as document
 * cards with the matched words highlighted; "No results" echoes the query.
 */
@Composable
fun SearchScreen(
    onBack: () -> Unit,
    onOpenDocument: (documentId: Long) -> Unit,
    onOpenCategory: (categoryId: Long) -> Unit,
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

    val listState = rememberLazyListState()
    // Like the other top bars: surfaceContainer only once content scrolls under it (section 11 E).
    val scrolled by remember { derivedStateOf { listState.canScrollBackward } }
    Scaffold(
        modifier = modifier,
        topBar = {
            SearchBar(
                scrolled = scrolled,
                query = state.query,
                onQueryChange = viewModel::onQueryChange,
                onSearch = {
                    viewModel.rememberQuery()
                    focusManager.clearFocus()
                },
                onBack = onBack,
                focusRequester = focusRequester,
            )
        },
    ) { padding ->
        val results = state.results
        val categories = remember(state.categoriesById) { state.categoriesById.values.toList() }
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding(),
            contentPadding = PaddingValues(vertical = Dimens.space8),
            verticalArrangement = Arrangement.spacedBy(Dimens.itemGap),
        ) {
            when {
                results == null -> {
                    if (state.recentSearches.isEmpty()) {
                        item(key = "intro") {
                            Text(
                                text = stringResource(R.string.search_intro),
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = animateListItem(
                                    Modifier.padding(horizontal = Dimens.screenPadding + Dimens.space4, vertical = Dimens.space8),
                                ),
                            )
                        }
                    } else {
                        item(key = "recent") {
                            RecentSearches(
                                recent = state.recentSearches,
                                onPick = viewModel::onQueryChange,
                                onRemove = viewModel::removeRecent,
                                onClearAll = viewModel::clearRecent,
                                modifier = animateListItem(),
                            )
                        }
                    }
                    if (categories.isNotEmpty()) {
                        item(key = "browse") {
                            BrowseByCategory(
                                categories = categories,
                                onOpenCategory = onOpenCategory,
                                modifier = animateListItem(Modifier.padding(top = Dimens.sectionGap - Dimens.itemGap)),
                            )
                        }
                    }
                }
                results.isEmpty() -> item(key = "none") {
                    EmptyState(
                        icon = Icons.Filled.Search,
                        title = stringResource(R.string.search_no_results_title),
                        body = stringResource(R.string.search_no_results_body, state.query.trim()),
                        modifier = animateListItem(Modifier.padding(top = 32.dp)),
                    )
                }
                else -> items(results, key = { it.id }) { document ->
                    DocumentCard(
                        document = document,
                        person = document.personId?.let(state.peopleById::get),
                        category = state.categoriesById[document.categoryId],
                        cover = state.covers[document.id],
                        card = state.cards[document.id],
                        onClick = {
                            viewModel.rememberQuery()
                            onOpenDocument(document.id)
                        },
                        today = state.today,
                        highlight = state.query,
                        fileText = state.fileTexts[document.id],
                        // Results that stay slide into place as the query narrows (section 11 E).
                        modifier = animateListItem(Modifier.padding(horizontal = Dimens.screenPadding)),
                    )
                }
            }
        }
    }
}

/** The back button and the query field as a large pill (`shapes.extraLarge`) docked at the top. */
@Composable
private fun SearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    onSearch: () -> Unit,
    onBack: () -> Unit,
    focusRequester: FocusRequester,
    scrolled: Boolean = false,
) {
    val container by animateColorAsState(
        targetValue = if (scrolled) MaterialTheme.colorScheme.surfaceContainer else MaterialTheme.colorScheme.surface,
        animationSpec = Motion.tween(LocalReducedMotion.current, Motion.DURATION_MEDIUM),
        label = "search bar",
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .drawBehind { drawRect(container) }
            .statusBarsPadding()
            .padding(start = Dimens.space4, end = Dimens.screenPadding, top = Dimens.space8, bottom = Dimens.space8),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BackButton(onBack)
        TextField(
            value = query,
            onValueChange = onQueryChange,
            placeholder = { Text(stringResource(R.string.search_hint), maxLines = 1, overflow = TextOverflow.Ellipsis) },
            singleLine = true,
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { onQueryChange("") }) {
                        Icon(Icons.Filled.Clear, contentDescription = stringResource(R.string.search_clear))
                    }
                }
            },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { onSearch() }),
            shape = MaterialTheme.shapes.extraLarge,
            colors = TextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
            ),
            modifier = Modifier
                .weight(1f)
                .focusRequester(focusRequester),
        )
    }
}

/** "Recent searches" with a Clear button, and the searches as chips (tap to search, × to remove). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RecentSearches(
    recent: List<String>,
    onPick: (String) -> Unit,
    onRemove: (String) -> Unit,
    onClearAll: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.padding(horizontal = Dimens.screenPadding)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SectionLabel(stringResource(R.string.search_recent), Modifier.weight(1f))
            TextButton(onClick = onClearAll) { Text(stringResource(R.string.search_clear_recent)) }
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(Dimens.space8),
            verticalArrangement = Arrangement.spacedBy(Dimens.space8),
        ) {
            recent.forEach { text -> RecentChip(text = text, onClick = { onPick(text) }, onRemove = { onRemove(text) }) }
        }
    }
}

/** A pill: the search text (tap to search again) and a separate remove button. */
@Composable
private fun RecentChip(text: String, onClick: () -> Unit, onRemove: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.pressScale(interaction),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable(interactionSource = interaction, indication = ripple(), role = Role.Button, onClick = onClick)
                    .heightIn(min = Dimens.minTouchTarget)
                    .padding(start = Dimens.space16, end = Dimens.space4, top = 14.dp, bottom = 14.dp),
            )
            IconButton(onClick = onRemove, modifier = Modifier.size(Dimens.minTouchTarget)) {
                Icon(
                    Icons.Filled.Close,
                    contentDescription = stringResource(R.string.search_remove_recent, text),
                    modifier = Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** A horizontal row of the categories (tinted icon + name); a tap opens that category's list. */
@Composable
private fun BrowseByCategory(
    categories: List<Category>,
    onOpenCategory: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Dimens.space8)) {
        SectionLabel(
            text = stringResource(R.string.search_browse_categories),
            modifier = Modifier.padding(horizontal = Dimens.screenPadding),
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = Dimens.screenPadding),
            horizontalArrangement = Arrangement.spacedBy(Dimens.space4),
        ) {
            items(categories, key = { it.id }) { category ->
                val interaction = remember { MutableInteractionSource() }
                Column(
                    modifier = Modifier
                        .pressScale(interaction)
                        .width(CategoryTileWidth)
                        .clip(MaterialTheme.shapes.medium)
                        .clickable(interactionSource = interaction, indication = ripple(), role = Role.Button) {
                            onOpenCategory(category.id)
                        }
                        .padding(vertical = Dimens.space8),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(Dimens.space8),
                ) {
                    CategoryBadge(category.iconKey, category.colorHex, size = 48.dp)
                    Text(
                        text = category.name,
                        style = MaterialTheme.typography.labelMedium,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.semantics { heading() },
    )
}

@ThemePreviews
@Composable
private fun SearchStartPreview() {
    PreviewSurface {
        Column {
            SearchBar(query = "", onQueryChange = {}, onSearch = {}, onBack = {}, focusRequester = remember { FocusRequester() })
            RecentSearches(recent = listOf("insurance", "passport", "AB-1234"), onPick = {}, onRemove = {}, onClearAll = {})
            BrowseByCategory(
                categories = listOf(
                    Category(id = 1, name = "Bills", iconKey = "receipt", colorHex = "#E53935"),
                    Category(id = 2, name = "Insurance", iconKey = "shield", colorHex = "#1E88E5"),
                    Category(id = 3, name = "Identity", iconKey = "badge", colorHex = "#8E24AA"),
                ),
                onOpenCategory = {},
                modifier = Modifier.padding(top = Dimens.space16),
            )
        }
    }
}
