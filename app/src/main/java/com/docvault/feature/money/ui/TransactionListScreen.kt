package com.docvault.feature.money.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.SwipeToDismissBoxDefaults
import androidx.compose.material3.SwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.docvault.R
import com.docvault.core.designsystem.Dimens
import com.docvault.core.designsystem.component.DocVaultFilterChip
import com.docvault.core.designsystem.component.DocVaultSnackbarHost
import com.docvault.core.designsystem.component.DocVaultTopBar
import com.docvault.core.designsystem.component.EmptyState
import com.docvault.core.designsystem.component.LoadingContent
import com.docvault.core.designsystem.component.RowsSkeleton
import com.docvault.core.designsystem.component.SingleChoiceSheet
import com.docvault.core.designsystem.component.SnackbarKind
import com.docvault.core.designsystem.component.rememberDocVaultTopBarScrollBehavior
import com.docvault.core.designsystem.component.showSnackbar
import com.docvault.core.designsystem.tabularNumbers
import com.docvault.core.designsystem.urgencyColors
import com.docvault.feature.documents.domain.ExpiryUrgency
import com.docvault.feature.money.domain.MoneyKind
import com.docvault.feature.money.domain.MoneyTransaction
import com.docvault.feature.money.domain.TransactionFilter
import com.docvault.feature.money.domain.TransactionKind
import com.docvault.feature.people.domain.PersonFilter
import kotlinx.coroutines.launch

private enum class ListPicker { CATEGORY, ACCOUNT, PERSON }

/**
 * Money → All transactions (section 17): `‹ month ›`, search on note and category, filters for
 * kind, category, Paid with and person (person only when family members exist), and the month's
 * transactions by day. Swipe a row to delete it; Undo brings it back.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransactionListScreen(
    onBack: () -> Unit,
    onOpenTransaction: (Long) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: TransactionListViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val resources = LocalResources.current
    val snackbarHostState = remember { SnackbarHostState() }
    var picker by rememberSaveable { mutableStateOf<ListPicker?>(null) }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is TransactionListEvent.Deleted -> launch {
                    val result = snackbarHostState.showSnackbar(
                        message = resources.getString(R.string.money_transaction_deleted),
                        kind = SnackbarKind.UNDO,
                        actionLabel = resources.getString(R.string.action_undo),
                        duration = SnackbarDuration.Long,
                    )
                    if (result == SnackbarResult.ActionPerformed) viewModel.undoDelete(event.transaction)
                }
            }
        }
    }

    val scrollBehavior = rememberDocVaultTopBarScrollBehavior()
    Scaffold(
        modifier = modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        snackbarHost = { DocVaultSnackbarHost(snackbarHostState) },
        topBar = {
            DocVaultTopBar(
                title = stringResource(R.string.money_all_transactions),
                scrollBehavior = scrollBehavior,
                onBack = onBack,
            )
        },
    ) { padding ->
        val filters = state.filters
        val edge = Modifier.padding(horizontal = Dimens.screenPadding)
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(bottom = Dimens.space24),
        ) {
            item(key = "month") {
                MonthSwitcher(
                    month = filters.month,
                    canGoForward = state.canGoForward,
                    onPrevious = viewModel::previousMonth,
                    onNext = viewModel::nextMonth,
                    modifier = Modifier.padding(horizontal = Dimens.space4),
                )
            }
            item(key = "search") {
                OutlinedTextField(
                    value = filters.query,
                    onValueChange = viewModel::setQuery,
                    placeholder = { Text(stringResource(R.string.money_search_hint)) },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    trailingIcon = {
                        if (filters.query.isNotEmpty()) {
                            IconButton(onClick = { viewModel.setQuery("") }) {
                                Icon(Icons.Filled.Clear, contentDescription = stringResource(R.string.money_search_clear))
                            }
                        }
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    modifier = edge.fillMaxWidth(),
                )
            }
            item(key = "filters") {
                FilterChips(state = state, viewModel = viewModel, onPick = { picker = it })
            }
            item(key = "summary") {
                ListSummary(state, edge.padding(top = Dimens.space4))
            }
            when {
                state.isLoading -> item(key = "loading") { RowsSkeleton(count = 6) }
                state.transactions.isEmpty() -> item(key = "empty") {
                    EmptyState(
                        icon = ImageVector.vectorResource(R.drawable.ic_payments),
                        title = stringResource(
                            if (filters.anyBesidesMonth) R.string.money_list_empty_filtered_title else R.string.money_list_empty_title,
                        ),
                        body = stringResource(
                            if (filters.anyBesidesMonth) R.string.money_list_empty_filtered_body else R.string.money_list_empty_body,
                        ),
                        actionLabel = if (filters.anyBesidesMonth) stringResource(R.string.money_clear_filters) else null,
                        onAction = if (filters.anyBesidesMonth) viewModel::clearFilters else null,
                        modifier = Modifier.padding(top = Dimens.space24),
                    )
                }
                else -> state.transactions.groupBy { it.date }.forEach { (date, transactions) ->
                    item(key = "day_$date") { DayHeader(date, state.today, edge) }
                    transactions.forEachIndexed { index, transaction ->
                        item(key = "tx_${transaction.id}") {
                            SwipeToDeleteRow(
                                transaction = transaction,
                                onDelete = { viewModel.delete(transaction) },
                                onClick = { onOpenTransaction(transaction.id) },
                                divider = index > 0,
                                modifier = Modifier.animateItem(),
                            )
                        }
                    }
                }
            }
        }
    }

    when (picker) {
        ListPicker.CATEGORY -> {
            val kind = state.filters.kind?.categoryKind
            val categories = state.categories.filter { kind == null || it.kind == kind }
            // "Other" exists for both kinds: with both listed, such names say which one they are.
            val twice = categories.groupingBy { it.name.lowercase() }.eachCount().filterValues { it > 1 }.keys
            SingleChoiceSheet(
                title = stringResource(R.string.money_category),
                options = listOf(null, TransactionFilter.NO_CATEGORY) + categories.map { it.id },
                selected = state.filters.categoryId,
                label = { id ->
                    val category = categories.firstOrNull { it.id == id }
                    when {
                        id == TransactionFilter.NO_CATEGORY -> stringResource(R.string.money_no_category)
                        category == null -> stringResource(R.string.money_filter_any_category)
                        category.name.lowercase() in twice -> "${category.name} · " + stringResource(
                            if (category.kind == MoneyKind.EXPENSE) R.string.money_kind_expense else R.string.money_kind_income,
                        )
                        else -> category.name
                    }
                },
                onSelect = viewModel::setCategory,
                onDismiss = { picker = null },
            )
        }
        ListPicker.ACCOUNT -> SingleChoiceSheet(
            title = stringResource(R.string.money_paid_with),
            options = listOf<Long?>(null) + state.accounts.map { it.id },
            selected = state.filters.accountId,
            label = { id -> state.accounts.firstOrNull { it.id == id }?.name ?: stringResource(R.string.money_filter_any_account) },
            onSelect = viewModel::setAccount,
            onDismiss = { picker = null },
        )
        ListPicker.PERSON -> SingleChoiceSheet(
            title = stringResource(R.string.money_person),
            options = listOf<PersonFilter>(PersonFilter.Everyone) + state.people.map { PersonFilter.Of(it.id) } + PersonFilter.Shared,
            selected = state.filters.person,
            label = { filter ->
                when (filter) {
                    PersonFilter.Everyone -> stringResource(R.string.person_filter_everyone)
                    PersonFilter.Shared -> stringResource(R.string.money_person_none)
                    is PersonFilter.Of -> state.people.firstOrNull { it.id == filter.personId }?.name.orEmpty()
                }
            },
            onSelect = viewModel::setPerson,
            onDismiss = { picker = null },
        )
        null -> Unit
    }
}

/** All · Expense · Income · Transfer, then Category, Paid with and Person pickers. */
@Composable
private fun FilterChips(state: TransactionListUiState, viewModel: TransactionListViewModel, onPick: (ListPicker) -> Unit) {
    val filters = state.filters
    LazyRow(
        contentPadding = PaddingValues(horizontal = Dimens.screenPadding, vertical = Dimens.space8),
        horizontalArrangement = Arrangement.spacedBy(Dimens.space8),
    ) {
        item {
            DocVaultFilterChip(selected = filters.kind == null, onClick = { viewModel.setKind(null) }, label = stringResource(R.string.money_filter_all))
        }
        listOf(TransactionKind.EXPENSE, TransactionKind.INCOME, TransactionKind.TRANSFER).forEach { kind ->
            item {
                DocVaultFilterChip(
                    selected = filters.kind == kind,
                    onClick = { viewModel.setKind(if (filters.kind == kind) null else kind) },
                    label = stringResource(kind.labelRes()),
                )
            }
        }
        if (filters.kind != TransactionKind.TRANSFER) {
            item {
                val category = state.categories.firstOrNull { it.id == filters.categoryId }
                DocVaultFilterChip(
                    selected = filters.categoryId != null,
                    onClick = { onPick(ListPicker.CATEGORY) },
                    label = category?.name ?: stringResource(
                        if (filters.categoryId == TransactionFilter.NO_CATEGORY) R.string.money_no_category else R.string.money_category,
                    ),
                    leadingIcon = category?.let { { MoneyCategoryIcon(it.iconKey, it.colorHex, size = FilterChipDefaults.IconSize + 6.dp) } },
                )
            }
        }
        item {
            val account = state.accounts.firstOrNull { it.id == filters.accountId }
            DocVaultFilterChip(
                selected = account != null,
                onClick = { onPick(ListPicker.ACCOUNT) },
                label = account?.name ?: stringResource(R.string.money_paid_with),
                leadingIcon = account?.let {
                    { Icon(painterResource(AccountTypes.iconRes(it.type)), contentDescription = null, modifier = Modifier.size(FilterChipDefaults.IconSize)) }
                },
            )
        }
        if (state.people.isNotEmpty()) {
            item {
                val label = when (val person = filters.person) {
                    PersonFilter.Everyone -> stringResource(R.string.money_person)
                    PersonFilter.Shared -> stringResource(R.string.money_person_none)
                    is PersonFilter.Of -> state.people.firstOrNull { it.id == person.personId }?.name ?: stringResource(R.string.money_person)
                }
                DocVaultFilterChip(selected = filters.person != PersonFilter.Everyone, onClick = { onPick(ListPicker.PERSON) }, label = label)
            }
        }
        if (filters.anyBesidesMonth) {
            item { AssistChip(onClick = viewModel::clearFilters, label = { Text(stringResource(R.string.money_clear_filters)) }) }
        }
    }
}

/** "12 transactions · Out ₹8,450 · In ₹85,000" for what the list shows. */
@Composable
private fun ListSummary(state: TransactionListUiState, modifier: Modifier = Modifier) {
    if (state.transactions.isEmpty()) return
    fun text(sums: List<CurrencySum>) = sums.joinToString(" + ") { MoneyText.amount(it.minor, it.currencyCode) }
    val parts = buildList {
        add(pluralStringResource(R.plurals.money_transaction_count, state.transactions.size, state.transactions.size))
        if (state.moneyOut.isNotEmpty()) add(stringResource(R.string.money_summary_out, text(state.moneyOut)))
        if (state.moneyIn.isNotEmpty()) add(stringResource(R.string.money_summary_in, text(state.moneyIn)))
    }
    Text(
        text = parts.joinToString(" · "),
        style = MaterialTheme.typography.bodyMedium.tabularNumbers(),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier,
    )
}

/** A [TransactionRow] that is swiped away to delete it (TalkBack: a "Delete" action). */
@Composable
private fun SwipeToDeleteRow(
    transaction: MoneyTransaction,
    onDelete: () -> Unit,
    onClick: () -> Unit,
    divider: Boolean,
    modifier: Modifier = Modifier,
) {
    // Plain remember, not saveable: after Undo the row comes back under the same list key, and a
    // restored "dismissed" state would delete it again at once.
    val threshold = SwipeToDismissBoxDefaults.positionalThreshold
    val dismissState = remember { SwipeToDismissBoxState(SwipeToDismissBoxValue.Settled, threshold) }
    LaunchedEffect(dismissState.currentValue) {
        if (dismissState.currentValue == SwipeToDismissBoxValue.EndToStart) onDelete()
    }
    val deleteLabel = stringResource(R.string.money_delete_transaction)
    SwipeToDismissBox(
        state = dismissState,
        enableDismissFromStartToEnd = false,
        backgroundContent = {
            val colors = urgencyColors(ExpiryUrgency.EXPIRED)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(colors.container)
                    .padding(horizontal = Dimens.screenPadding + Dimens.space4),
                contentAlignment = Alignment.CenterEnd,
            ) {
                Icon(Icons.Outlined.Delete, contentDescription = null, tint = colors.content)
            }
        },
        modifier = modifier.semantics {
            customActions = listOf(
                CustomAccessibilityAction(deleteLabel) {
                    onDelete()
                    true
                },
            )
        },
    ) {
        TransactionRow(
            transaction = transaction,
            onClick = onClick,
            divider = divider,
            modifier = Modifier
                .background(MaterialTheme.colorScheme.background)
                .padding(horizontal = Dimens.screenPadding),
        )
    }
}
