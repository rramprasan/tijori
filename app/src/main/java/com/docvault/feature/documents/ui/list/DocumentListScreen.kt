package com.docvault.feature.documents.ui.list

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Badge
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.docvault.R
import com.docvault.core.designsystem.Dimens
import com.docvault.core.designsystem.ListEntrance
import com.docvault.core.designsystem.LocalReducedMotion
import com.docvault.core.designsystem.Motion
import com.docvault.core.designsystem.PreviewSurface
import com.docvault.core.designsystem.ThemePreviews
import com.docvault.core.designsystem.animateListItem
import com.docvault.core.designsystem.component.AddDocumentFab
import com.docvault.core.designsystem.component.DocVaultBottomSheet
import com.docvault.core.designsystem.component.DocVaultTopBar
import com.docvault.core.designsystem.component.DocumentRowsSkeleton
import com.docvault.core.designsystem.component.EmptyState
import com.docvault.core.designsystem.component.LoadingContent
import com.docvault.core.designsystem.component.RollingText
import com.docvault.core.designsystem.component.ScrollToStartOnChange
import com.docvault.core.designsystem.component.SheetPadding
import com.docvault.core.designsystem.component.SingleChoiceSheet
import com.docvault.core.designsystem.component.rememberDocVaultTopBarScrollBehavior
import com.docvault.core.designsystem.component.rememberFabScrollExpansion
import com.docvault.core.designsystem.component.rememberRollDirection
import com.docvault.core.designsystem.rememberListEntrance
import com.docvault.core.designsystem.riseIn
import com.docvault.core.designsystem.tabularNumbers
import com.docvault.core.designsystem.urgencyColors
import com.docvault.feature.categories.domain.Category
import com.docvault.feature.documents.domain.ExpiryUrgency
import com.docvault.feature.documents.ui.components.DocumentRow
import com.docvault.feature.documents.ui.components.SAVED_HIGHLIGHT_MS
import com.docvault.feature.people.ui.PersonFilterRow
import kotlinx.coroutines.delay
import java.util.Locale

/** Space between two category tabs. */
private val TabGap = 20.dp

/** The selected tab's underline. */
private val TabLineHeight = 2.5.dp

/**
 * Documents (section 16, Ledger). Under the title (with its count): a search field that opens
 * Search, the person chips (once someone is added), then a bar that sticks under the title while
 * scrolling: category tabs with counts (not inside one category) and a row with the sort
 * ("⇅ Expiry date", opens the sort sheet) and Filter (opens a sheet: Has expiry, Expired,
 * Favorites; a badge counts the ones on). Documents are ledger rows ([DocumentRow]); sorted by
 * expiry date they sit under labels (Expired · This week · This month · Later · No expiry date).
 *
 * Used by the Documents tab and by every list opened from Home (a category, favorites, expiring…).
 * @param onBack null on the Documents tab (no back arrow there).
 * @param onAddDocument receives the category and family member to preselect (the list's, if any).
 * @param highlightedDocumentId a document that was just saved: its row glows softly once (D5).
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
    ScrollToStartOnChange(
        listState,
        key = state.sort.name + state.filters.sorted().joinToString() + state.personFilter + state.selectedTabId,
    )

    val title = when {
        state.categoryId != null -> state.categoryName.orEmpty()
        state.favoritesOnly -> stringResource(R.string.home_favorites)
        onBack == null -> stringResource(R.string.nav_documents)
        else -> stringResource(R.string.documents_all)
    }
    // A new document starts in the list's category, or in the selected tab's.
    val addCategoryId = state.categoryId ?: state.selectedTabId
    val onAdd = { onAddDocument(addCategoryId, state.filteredPersonId) }

    val scrollBehavior = rememberDocVaultTopBarScrollBehavior()
    val fab = rememberFabScrollExpansion()
    val atTop by remember { derivedStateOf { listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0 } }
    Scaffold(
        modifier = modifier
            .nestedScroll(scrollBehavior.nestedScrollConnection)
            .nestedScroll(fab.connection),
        topBar = {
            DocVaultTopBar(
                title = title,
                scrollBehavior = scrollBehavior,
                onBack = onBack,
                count = state.totalCount.takeIf { !state.isLoading && it > 0 },
            )
        },
        floatingActionButton = { AddDocumentFab(expanded = fab.expanded || atTop, onClick = onAdd) },
    ) { padding ->
        val entrance = rememberListEntrance(ready = !state.isLoading)
        // Nothing for 200 ms, then a skeleton of the rows; the list cross-fades in (section 11 E).
        LoadingContent(
            loading = state.isLoading,
            skeleton = { DocumentRowsSkeleton(Modifier.padding(top = padding.calculateTopPadding() + Dimens.space8)) },
            modifier = Modifier.fillMaxSize(),
        ) {
            DocumentList(
                state = state,
                listState = listState,
                entrance = entrance,
                highlightedDocumentId = highlightedDocumentId,
                onOpenDocument = onOpenDocument,
                onAdd = onAdd,
                onSearch = onSearch,
                viewModel = viewModel,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = padding.calculateTopPadding()),
                bottomPadding = padding.calculateBottomPadding(),
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DocumentList(
    state: DocumentListUiState,
    listState: LazyListState,
    entrance: ListEntrance,
    highlightedDocumentId: Long?,
    onOpenDocument: (Long) -> Unit,
    onAdd: () -> Unit,
    onSearch: () -> Unit,
    viewModel: DocumentListViewModel,
    modifier: Modifier = Modifier,
    bottomPadding: Dp = 0.dp,
) {
    val hasDocuments = state.unfilteredCount > 0
    val showPeople = hasDocuments && state.people.isNotEmpty()
    // search, people?, then the sticking bar.
    val barIndex = if (showPeople) 2 else 1
    val barStuck by remember(barIndex) {
        derivedStateOf {
            listState.firstVisibleItemIndex > barIndex ||
                (listState.firstVisibleItemIndex == barIndex && listState.firstVisibleItemScrollOffset > 0)
        }
    }
    LazyColumn(
        state = listState,
        // Room for the FAB under the last row.
        contentPadding = PaddingValues(bottom = bottomPadding + 88.dp),
        modifier = modifier,
    ) {
        if (!hasDocuments) {
            item(key = "empty", contentType = "empty") {
                EmptyState(
                    icon = ImageVector.vectorResource(R.drawable.ic_category_folder),
                    title = stringResource(R.string.documents_empty_title),
                    body = stringResource(R.string.documents_empty_body),
                    actionLabel = stringResource(R.string.action_add_document),
                    onAction = onAdd,
                    modifier = Modifier.padding(top = 48.dp),
                )
            }
            return@LazyColumn
        }
        item(key = "search", contentType = "search") {
            SearchField(
                onClick = onSearch,
                modifier = Modifier.padding(horizontal = Dimens.screenPadding, vertical = Dimens.space8),
            )
        }
        if (showPeople) {
            // Section 14: whose documents.
            item(key = "people", contentType = "people") {
                PersonFilterRow(
                    people = state.people,
                    selected = state.personFilter,
                    onSelect = viewModel::setPersonFilter,
                    modifier = Modifier.padding(top = Dimens.space4),
                )
            }
        }
        stickyHeader(key = "bar", contentType = "bar") {
            ListBar(
                state = state,
                stuck = barStuck,
                onSelectTab = viewModel::setTab,
                onSort = viewModel::setSort,
                onToggleFilter = viewModel::toggleFilter,
                onClearFilters = viewModel::clearFilters,
            )
        }
        if (state.documents.isEmpty()) {
            item(key = "filtered_empty", contentType = "empty") {
                EmptyState(
                    icon = ImageVector.vectorResource(R.drawable.ic_category_folder),
                    title = stringResource(R.string.documents_filtered_empty_title),
                    body = stringResource(R.string.documents_filtered_empty_body),
                    actionLabel = if (state.filters.isNotEmpty()) stringResource(R.string.documents_filter_clear) else null,
                    onAction = viewModel::clearFilters,
                    modifier = Modifier.padding(top = Dimens.space24),
                )
            }
            return@LazyColumn
        }
        var row = 0
        state.groups.forEachIndexed { index, group ->
            group.header?.let { header ->
                val labelRow = row++
                item(key = "header_${header.name}", contentType = "header") {
                    GroupLabel(
                        group = header,
                        count = group.documents.size,
                        first = index == 0,
                        modifier = animateListItem(Modifier.riseIn(entrance, labelRow)),
                    )
                }
            }
            val firstRow = row
            row += group.documents.size
            itemsIndexed(group.documents, key = { _, it -> it.id }, contentType = { _, _ -> "document" }) { i, document ->
                DocumentRow(
                    document = document,
                    category = state.categoriesById[document.categoryId],
                    cover = state.covers[document.id],
                    card = state.cards[document.id],
                    onClick = { onOpenDocument(document.id) },
                    today = state.today,
                    divider = i > 0,
                    justSaved = document.id == highlightedDocumentId,
                    showFavorite = !state.favoritesOnly,
                    person = document.personId?.let(state.peopleById::get),
                    modifier = animateListItem(
                        Modifier
                            .riseIn(entrance, firstRow + i)
                            .padding(horizontal = Dimens.screenPadding),
                    ),
                )
            }
        }
    }
}

/**
 * A field-shaped button that opens Search (most people open this tab to find one document): the
 * hint on a soft fill.
 */
@Composable
private fun SearchField(onClick: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = Dimens.minTouchTarget)
            .clip(MaterialTheme.shapes.medium)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .clickable(role = Role.Button, onClickLabel = stringResource(R.string.search_title), onClick = onClick)
            .padding(horizontal = Dimens.space16, vertical = Dimens.space12),
        horizontalArrangement = Arrangement.spacedBy(Dimens.space12),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            Icons.Filled.Search,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
        Text(
            text = stringResource(R.string.search_hint),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * The bar that sticks under the title: category tabs (when [DocumentListUiState.showTabs]) over a
 * hairline, then sort and Filter. Takes the title bar's scrolled color once it is [stuck].
 */
@Composable
private fun ListBar(
    state: DocumentListUiState,
    stuck: Boolean,
    onSelectTab: (Long?) -> Unit,
    onSort: (DocumentSort) -> Unit,
    onToggleFilter: (DocumentFilter) -> Unit,
    onClearFilters: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val reduced = LocalReducedMotion.current
    val background by animateColorAsState(
        if (stuck) MaterialTheme.colorScheme.surfaceContainer else MaterialTheme.colorScheme.surface,
        Motion.tween(reduced, Motion.DURATION_SHORT),
        label = "barBackground",
    )
    Column(modifier.fillMaxWidth().background(background)) {
        if (state.showTabs) {
            CategoryTabs(
                tabs = state.tabs,
                allCount = state.allCount,
                selectedId = state.selectedTabId,
                onSelect = onSelectTab,
            )
            HorizontalDivider(thickness = Dimens.hairline, color = MaterialTheme.colorScheme.outlineVariant)
        }
        SortFilterRow(
            sort = state.sort,
            filters = state.filters,
            showFavoritesFilter = !state.favoritesOnly,
            onSort = onSort,
            onToggleFilter = onToggleFilter,
            onClearFilters = onClearFilters,
        )
        if (stuck) HorizontalDivider(thickness = Dimens.hairline, color = MaterialTheme.colorScheme.outlineVariant)
    }
}

/** "All 24 · Insurance 5 · Identity 6 …": one line that scrolls sideways, the selected tab underlined. */
@Composable
private fun CategoryTabs(
    tabs: List<CategoryTab>,
    allCount: Int,
    selectedId: Long?,
    onSelect: (Long?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    val label = stringResource(R.string.documents_tabs_label)
    fun pick(id: Long?) {
        if (id == selectedId) return
        haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
        onSelect(id)
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .semantics { contentDescription = label }
            .selectableGroup()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = Dimens.screenPadding),
        horizontalArrangement = Arrangement.spacedBy(TabGap),
    ) {
        CategoryTabItem(stringResource(R.string.documents_tab_all), allCount, selected = selectedId == null, onClick = { pick(null) })
        tabs.forEach { tab ->
            CategoryTabItem(
                label = tab.category.name,
                count = tab.count,
                selected = tab.category.id == selectedId,
                onClick = { pick(tab.category.id) },
            )
        }
    }
}

@Composable
private fun CategoryTabItem(label: String, count: Int, selected: Boolean, onClick: () -> Unit) {
    val reduced = LocalReducedMotion.current
    val line = MaterialTheme.colorScheme.primary
    val lineAlpha by animateFloatAsState(if (selected) 1f else 0f, Motion.tween(reduced, Motion.DURATION_SHORT), label = "tabLine")
    val textColor by animateColorAsState(
        if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
        Motion.tween(reduced, Motion.DURATION_SHORT),
        label = "tabText",
    )
    Row(
        modifier = Modifier
            .heightIn(min = Dimens.minTouchTarget)
            .selectable(selected = selected, role = Role.Tab, onClick = onClick)
            .drawBehind {
                if (lineAlpha > 0f) {
                    val h = TabLineHeight.toPx()
                    drawRect(line.copy(alpha = lineAlpha), topLeft = Offset(0f, size.height - h), size = Size(size.width, h))
                }
            }
            .padding(top = Dimens.space12, bottom = Dimens.space12),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = label, style = MaterialTheme.typography.titleSmall, color = textColor, maxLines = 1)
        Text(
            text = count.toString(),
            style = MaterialTheme.typography.bodyMedium.tabularNumbers(),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}

/** Sort on the left ("⇅ Expiry date", opens the sort sheet), Filter on the right with a badge. */
@Composable
private fun SortFilterRow(
    sort: DocumentSort,
    filters: Set<DocumentFilter>,
    showFavoritesFilter: Boolean,
    onSort: (DocumentSort) -> Unit,
    onToggleFilter: (DocumentFilter) -> Unit,
    onClearFilters: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var sortOpen by rememberSaveable { mutableStateOf(false) }
    var filterOpen by rememberSaveable { mutableStateOf(false) }
    val haptics = LocalHapticFeedback.current
    val sortLabel = stringResource(sort.labelRes())
    val sortSpoken = stringResource(R.string.documents_sort_spoken, sortLabel)
    // Favorites can't be on in a list of only favorites, so it doesn't count there.
    val activeFilters = filters.count { it != DocumentFilter.FAVORITES || showFavoritesFilter }
    val filterSpoken = if (activeFilters > 0) {
        pluralStringResource(R.plurals.documents_filter_on, activeFilters, activeFilters)
    } else {
        stringResource(R.string.documents_filter)
    }
    Row(
        // TextButton's own 12 dp inset puts the icons on the 16 dp screen edge.
        modifier = modifier.fillMaxWidth().padding(horizontal = Dimens.space4),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TextButton(
            onClick = { sortOpen = true },
            colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
            modifier = Modifier.semantics { contentDescription = sortSpoken },
        ) {
            Icon(painterResource(R.drawable.ic_sort), contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(Dimens.space8))
            Text(sortLabel, style = MaterialTheme.typography.labelLarge, maxLines = 1)
        }
        Spacer(Modifier.weight(1f))
        TextButton(
            onClick = { filterOpen = true },
            colors = ButtonDefaults.textButtonColors(
                contentColor = if (activeFilters > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            ),
            modifier = Modifier.semantics { contentDescription = filterSpoken },
        ) {
            Icon(painterResource(R.drawable.ic_filter_list), contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(Dimens.space8))
            Text(stringResource(R.string.documents_filter), style = MaterialTheme.typography.labelLarge, maxLines = 1)
            if (activeFilters > 0) {
                Spacer(Modifier.width(Dimens.space8))
                Badge(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ) { Text(activeFilters.toString()) }
            }
        }
    }
    if (sortOpen) {
        SingleChoiceSheet(
            title = stringResource(R.string.documents_sort),
            options = DocumentSort.entries,
            selected = sort,
            label = { stringResource(it.labelRes()) },
            onSelect = { option ->
                haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                onSort(option)
            },
            onDismiss = { sortOpen = false },
        )
    }
    if (filterOpen) {
        FilterSheet(
            filters = filters,
            showFavoritesFilter = showFavoritesFilter,
            onToggle = { filter ->
                haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                onToggleFilter(filter)
            },
            onClear = onClearFilters,
            onDismiss = { filterOpen = false },
        )
    }
}

/** Filters that combine (all must match): a checkbox row each; stays open while ticking. */
@Composable
private fun FilterSheet(
    filters: Set<DocumentFilter>,
    showFavoritesFilter: Boolean,
    onToggle: (DocumentFilter) -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit,
) {
    DocVaultBottomSheet(onDismiss = onDismiss, title = stringResource(R.string.documents_filter)) {
        val sheet = this
        DocumentFilter.entries
            .filter { it != DocumentFilter.FAVORITES || showFavoritesFilter }
            .forEach { filter ->
                val checked = filter in filters
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .toggleable(value = checked, role = Role.Checkbox, onValueChange = { onToggle(filter) })
                        .padding(horizontal = SheetPadding, vertical = Dimens.space4),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(filter.labelRes()),
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.weight(1f),
                    )
                    Checkbox(checked = checked, onCheckedChange = null)
                }
            }
        if (filters.isNotEmpty()) {
            TextButton(
                onClick = { sheet.closeThen(onClear) },
                modifier = Modifier.padding(start = SheetPadding - Dimens.space12, top = Dimens.space8),
            ) { Text(stringResource(R.string.documents_filter_clear)) }
        }
    }
}

/**
 * A group label (section 16, Ledger): letter-spaced capitals with the count, "EXPIRED · 1" in the
 * expired color (the word says it too, so it isn't color only). The count rolls when it changes.
 */
@Composable
private fun GroupLabel(group: ExpiryGroup, count: Int, first: Boolean, modifier: Modifier = Modifier) {
    val text = stringResource(R.string.section_header_count, stringResource(group.labelRes()), count)
    val color = if (group == ExpiryGroup.EXPIRED) {
        urgencyColors(ExpiryUrgency.EXPIRED).accent
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    RollingText(
        text = text.uppercase(Locale.getDefault()),
        rollUp = rememberRollDirection(count.toLong()),
        style = MaterialTheme.typography.labelLarge.copy(letterSpacing = 1.4.sp).tabularNumbers(),
        color = color,
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .padding(
                start = Dimens.screenPadding,
                end = Dimens.screenPadding,
                top = if (first) Dimens.space8 else Dimens.space24,
                bottom = Dimens.space4,
            )
            // TalkBack reads it as written, not spelled out.
            .clearAndSetSemantics {
                heading()
                contentDescription = text
            },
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
private fun ListBarPreview() {
    val insurance = Category(id = 1, name = "Insurance", iconKey = "shield", colorHex = "#1E88E5")
    val identity = Category(id = 2, name = "Identity", iconKey = "badge", colorHex = "#8E24AA")
    PreviewSurface {
        Column {
            SearchField(onClick = {}, modifier = Modifier.padding(Dimens.screenPadding))
            ListBar(
                state = DocumentListUiState(
                    isLoading = false,
                    sort = DocumentSort.EXPIRY_DATE,
                    filters = setOf(DocumentFilter.HAS_EXPIRY),
                    showTabs = true,
                    tabs = listOf(CategoryTab(insurance, 5), CategoryTab(identity, 6)),
                    allCount = 24,
                ),
                stuck = false,
                onSelectTab = {},
                onSort = {},
                onToggleFilter = {},
                onClearFilters = {},
            )
            GroupLabel(ExpiryGroup.EXPIRED, 1, first = true)
            GroupLabel(ExpiryGroup.THIS_MONTH, 2, first = false)
        }
    }
}
