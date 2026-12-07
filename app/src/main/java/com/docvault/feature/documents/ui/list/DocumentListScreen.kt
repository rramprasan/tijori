package com.docvault.feature.documents.ui.list

import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.docvault.R
import com.docvault.core.designsystem.component.SingleChoiceSheet
import com.docvault.core.designsystem.Dimens
import com.docvault.core.designsystem.PreviewSurface
import com.docvault.core.designsystem.ThemePreviews
import com.docvault.core.designsystem.FabCornerRadius
import com.docvault.core.designsystem.SharedKeys
import com.docvault.core.designsystem.animateListItem
import com.docvault.core.designsystem.rememberListEntrance
import com.docvault.core.designsystem.riseIn
import com.docvault.core.designsystem.tabularNumbers
import com.docvault.core.designsystem.component.DocVaultFilterChip
import com.docvault.core.designsystem.component.DocumentCardsSkeleton
import com.docvault.core.designsystem.component.LoadingContent
import com.docvault.core.designsystem.component.RollingText
import com.docvault.core.designsystem.component.rememberRollDirection
import com.docvault.core.designsystem.sharedContainer
import com.docvault.core.designsystem.component.DocVaultTopBar
import com.docvault.core.designsystem.component.EmptyState
import com.docvault.core.designsystem.component.ScrollToStartOnChange
import com.docvault.core.designsystem.component.rememberDocVaultTopBarScrollBehavior
import com.docvault.core.designsystem.pressScale
import com.docvault.feature.documents.ui.components.DocumentCard
import com.docvault.feature.documents.ui.components.SAVED_HIGHLIGHT_MS
import com.docvault.feature.people.ui.PersonFilterRow
import kotlinx.coroutines.delay

/**
 * A list of documents with a sort chip and filter chips. Sorted by expiry date, the list is split
 * under sticky headers (Expired · This week · This month · Later · No expiry date).
 * @param onBack null on the Documents tab (no back arrow there).
 * @param onAddDocument receives the category and family member to preselect (the list's, if any).
 * @param highlightedDocumentId a document that was just saved: its card glows softly once (D5).
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun DocumentListScreen(
    onOpenDocument: (documentId: Long) -> Unit,
    onAddDocument: (categoryId: Long?, personId: Long?) -> Unit,
    onSearch: () -> Unit,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    highlightedDocumentId: Long? = null,
    onHighlightShown: () -> Unit = {},
    viewModel: DocumentListViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(highlightedDocumentId, state.isLoading) {
        if (highlightedDocumentId != null && !state.isLoading) {
            delay(SAVED_HIGHLIGHT_MS.toLong())
            onHighlightShown()
        }
    }
    val listState = rememberLazyListState()
    ScrollToStartOnChange(listState, key = state.sort.name + state.filters.sorted().joinToString() + state.personFilter)

    val title = when {
        state.categoryId != null -> state.categoryName.orEmpty()
        state.favoritesOnly -> stringResource(R.string.home_favorites)
        else -> stringResource(R.string.documents_all)
    }

    val scrollBehavior = rememberDocVaultTopBarScrollBehavior()
    Scaffold(
        modifier = modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            DocVaultTopBar(
                title = title,
                scrollBehavior = scrollBehavior,
                onBack = onBack,
                actions = {
                    IconButton(onClick = onSearch) {
                        Icon(Icons.Filled.Search, contentDescription = stringResource(R.string.search_title))
                    }
                },
            )
        },
        floatingActionButton = {
            // Add document grows out of it (D4).
            FloatingActionButton(
                onClick = { onAddDocument(state.categoryId, state.filteredPersonId) },
                modifier = Modifier.sharedContainer(SharedKeys.ADD_DOCUMENT, cornerRadius = FabCornerRadius),
            ) {
                Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.action_add_document))
            }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            // Section 14: whose documents, above the sort / filter chips (only once a person exists).
            PersonFilterRow(
                people = state.people,
                selected = state.personFilter,
                onSelect = viewModel::setPersonFilter,
                modifier = Modifier.padding(bottom = Dimens.space4),
            )
            ChipRow(
                sort = state.sort,
                filters = state.filters,
                showFavoritesFilter = !state.favoritesOnly,
                onSort = viewModel::setSort,
                onToggleFilter = viewModel::toggleFilter,
            )
            val entrance = rememberListEntrance(ready = !state.isLoading)
            // Nothing for 200 ms, then card skeletons; the list cross-fades in (section 11 E).
            LoadingContent(
                loading = state.isLoading,
                skeleton = { DocumentCardsSkeleton() },
                modifier = Modifier.fillMaxSize(),
            ) {
                if (state.documents.isEmpty()) {
                    EmptyState(
                        icon = ImageVector.vectorResource(R.drawable.ic_category_folder),
                        title = stringResource(
                            if (state.unfilteredCount == 0) R.string.documents_empty_title else R.string.documents_filtered_empty_title,
                        ),
                        body = stringResource(
                            if (state.unfilteredCount == 0) R.string.documents_empty_body else R.string.documents_filtered_empty_body,
                        ),
                        actionLabel = if (state.unfilteredCount == 0) stringResource(R.string.action_add_document) else null,
                        onAction = { onAddDocument(state.categoryId, state.filteredPersonId) },
                        modifier = Modifier.padding(top = 48.dp),
                    )
                } else {
                    LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(
                            start = Dimens.screenPadding,
                            end = Dimens.screenPadding,
                            top = Dimens.space8,
                            bottom = 88.dp,
                        ),
                        verticalArrangement = Arrangement.spacedBy(Dimens.itemGap),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        var row = 0
                        state.groups.forEachIndexed { index, group ->
                            group.header?.let { header ->
                                val headerRow = row++
                                stickyHeader(key = "header_${header.name}", contentType = "header") {
                                    GroupHeader(
                                        label = stringResource(header.labelRes()),
                                        count = group.documents.size,
                                        first = index == 0,
                                        modifier = Modifier.riseIn(entrance, headerRow),
                                    )
                                }
                            }
                            val firstRow = row
                            row += group.documents.size
                            itemsIndexed(group.documents, key = { _, it -> it.id }, contentType = { _, _ -> "document" }) { i, document ->
                                DocumentCard(
                                    document = document,
                                    category = state.categoriesById[document.categoryId],
                                    cover = state.covers[document.id],
                                    card = state.cards[document.id],
                                    onClick = { onOpenDocument(document.id) },
                                    today = state.today,
                                    justSaved = document.id == highlightedDocumentId,
                                    person = document.personId?.let(state.peopleById::get),
                                    modifier = animateListItem(Modifier.riseIn(entrance, firstRow + i)),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Sort chip ("Sort: Expiry date ▾", opens the sort menu) followed by the filter chips. */
@Composable
private fun ChipRow(
    sort: DocumentSort,
    filters: Set<DocumentFilter>,
    showFavoritesFilter: Boolean,
    onSort: (DocumentSort) -> Unit,
    onToggleFilter: (DocumentFilter) -> Unit,
    modifier: Modifier = Modifier,
) {
    var sortMenuOpen by remember { mutableStateOf(false) }
    val haptics = LocalHapticFeedback.current
    Row(
        modifier = modifier
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = Dimens.screenPadding),
        horizontalArrangement = Arrangement.spacedBy(Dimens.space8),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box {
            val sortInteraction = remember { MutableInteractionSource() }
            AssistChip(
                onClick = { sortMenuOpen = true },
                interactionSource = sortInteraction,
                modifier = Modifier.pressScale(sortInteraction),
                label = { Text(stringResource(R.string.documents_sort_chip, stringResource(sort.labelRes()))) },
                trailingIcon = {
                    Icon(Icons.Filled.ArrowDropDown, contentDescription = null, Modifier.size(AssistChipDefaults.IconSize))
                },
            )
            if (sortMenuOpen) {
                SingleChoiceSheet(
                    title = stringResource(R.string.documents_sort),
                    options = DocumentSort.entries,
                    selected = sort,
                    label = { stringResource(it.labelRes()) },
                    onSelect = { option ->
                        haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        onSort(option)
                    },
                    onDismiss = { sortMenuOpen = false },
                )
            }
        }
        DocumentFilter.entries
            .filter { it != DocumentFilter.FAVORITES || showFavoritesFilter }
            .forEach { filter ->
                DocVaultFilterChip(
                    selected = filter in filters,
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        onToggleFilter(filter)
                    },
                    label = stringResource(filter.labelRes()),
                )
            }
    }
}

/** Sticky "This week · 3" header; opaque so cards scroll under it. The count rolls when it changes. */
@Composable
private fun GroupHeader(label: String, count: Int, first: Boolean, modifier: Modifier = Modifier) {
    RollingText(
        text = stringResource(R.string.section_header_count, label, count),
        rollUp = rememberRollDirection(count.toLong()),
        style = MaterialTheme.typography.titleSmall.tabularNumbers(),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .padding(top = if (first) Dimens.space4 else Dimens.space16, bottom = Dimens.space4)
            .semantics { heading() },
    )
}

private fun DocumentSort.labelRes(): Int = when (this) {
    DocumentSort.RECENTLY_ADDED -> R.string.sort_recently_added
    DocumentSort.TITLE -> R.string.sort_title
    DocumentSort.EXPIRY_DATE -> R.string.sort_expiry_date
}

private fun DocumentFilter.labelRes(): Int = when (this) {
    DocumentFilter.HAS_EXPIRY -> R.string.filter_has_expiry
    DocumentFilter.EXPIRED -> R.string.filter_expired
    DocumentFilter.FAVORITES -> R.string.filter_favorites
}

private fun ExpiryGroup.labelRes(): Int = when (this) {
    ExpiryGroup.EXPIRED -> R.string.documents_group_expired
    ExpiryGroup.THIS_WEEK -> R.string.reminders_this_week
    ExpiryGroup.THIS_MONTH -> R.string.reminders_this_month
    ExpiryGroup.LATER -> R.string.reminders_later
    ExpiryGroup.NO_DATE -> R.string.documents_group_no_date
}

@ThemePreviews
@Composable
private fun ChipRowAndHeaderPreview() {
    PreviewSurface {
        Column(verticalArrangement = Arrangement.spacedBy(Dimens.space8)) {
            ChipRow(
                sort = DocumentSort.EXPIRY_DATE,
                filters = setOf(DocumentFilter.HAS_EXPIRY),
                showFavoritesFilter = true,
                onSort = {},
                onToggleFilter = {},
            )
            Column(Modifier.padding(horizontal = Dimens.screenPadding)) {
                GroupHeader("Expired", 1, first = true)
                GroupHeader("This week", 3, first = false)
            }
        }
    }
}
