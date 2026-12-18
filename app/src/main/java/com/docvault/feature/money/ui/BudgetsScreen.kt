package com.docvault.feature.money.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.docvault.R
import com.docvault.core.designsystem.Dimens
import com.docvault.core.designsystem.PreviewSurface
import com.docvault.core.designsystem.ThemePreviews
import com.docvault.core.designsystem.component.DocVaultTopBar
import com.docvault.core.designsystem.component.LoadingContent
import com.docvault.core.designsystem.component.RowsSkeleton
import com.docvault.core.designsystem.component.rememberDocVaultTopBarScrollBehavior
import com.docvault.core.designsystem.tabularNumbers
import com.docvault.core.util.Money
import com.docvault.feature.money.domain.Budget
import com.docvault.feature.money.domain.MoneyCategory
import com.docvault.feature.money.domain.MoneyKind
import com.docvault.feature.reminders.ui.AskNotificationPermissionOnce
import com.docvault.feature.reminders.ui.NotificationsOffBanner
import com.docvault.feature.reminders.ui.rememberNotificationAccess

/**
 * Money → Budgets (section 17 part D): what the budgets add up to, then every expense category
 * with its monthly limit ("No budget") and what it spent this month. Tap one to set, change or
 * remove its limit.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BudgetsScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: BudgetsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val permissionAsked by viewModel.notificationPermissionAsked.collectAsStateWithLifecycle()
    val notificationAccess = rememberNotificationAccess(permissionAsked, viewModel::onNotificationPermissionAsked)
    AskNotificationPermissionOnce(notificationAccess, hasReminders = state.hasBudgets)
    LifecycleResumeEffect(viewModel) {
        viewModel.refresh()
        onPauseOrDispose { }
    }
    // The category whose limit is being typed, and the text (Compose state, as D180).
    var editing by rememberSaveable { mutableStateOf<Long?>(null) }
    var amount by rememberSaveable { mutableStateOf("") }
    var error by rememberSaveable { mutableStateOf(false) }

    val scrollBehavior = rememberDocVaultTopBarScrollBehavior()
    val edge = Modifier.padding(horizontal = Dimens.screenPadding)
    Scaffold(
        modifier = modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = { DocVaultTopBar(title = stringResource(R.string.budgets_title), scrollBehavior = scrollBehavior, onBack = onBack) },
    ) { padding ->
        LoadingContent(
            loading = state.isLoading,
            skeleton = { RowsSkeleton(count = 6) },
            modifier = Modifier.fillMaxSize().padding(padding),
        ) {
            LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = Dimens.space24)) {
                item(key = "intro") {
                    Text(
                        text = stringResource(R.string.budgets_intro),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = edge.padding(bottom = Dimens.space12),
                    )
                }
                if (state.hasBudgets && !notificationAccess.canPost) {
                    item(key = "notifications_off") {
                        NotificationsOffBanner(
                            onTurnOn = notificationAccess::turnOn,
                            body = stringResource(R.string.budgets_notifications_off),
                            modifier = edge.padding(bottom = Dimens.space12),
                        )
                    }
                }
                if (state.totalMinor > 0) {
                    item(key = "total") {
                        Text(
                            text = stringResource(R.string.budgets_total, MoneyText.amount(state.totalMinor, state.currencyCode)),
                            style = MaterialTheme.typography.titleMedium.tabularNumbers(),
                            modifier = edge.padding(vertical = Dimens.space8),
                        )
                    }
                }
                state.rows.forEachIndexed { index, row ->
                    item(key = "category_${row.category.id}") {
                        BudgetCategoryItem(
                            row = row,
                            currencyCode = state.currencyCode,
                            divider = index > 0,
                            onClick = {
                                editing = row.category.id
                                amount = row.budget?.let { Money.toInput(it.limitMinor, it.currencyCode) }.orEmpty()
                                error = false
                            },
                            modifier = edge,
                        )
                    }
                }
            }
        }
    }

    val row = state.rows.firstOrNull { it.category.id == editing }
    if (editing != null && row != null) {
        BudgetDialog(
            row = row,
            currencyCode = state.currencyCode,
            amount = amount,
            error = error,
            onAmountChange = {
                amount = it
                error = false
            },
            onSave = {
                if (viewModel.save(row.category.id, amount)) editing = null else error = true
            },
            onRemove = {
                viewModel.remove(row.category.id)
                editing = null
            },
            onDismiss = { editing = null },
        )
    }
}

/** A category: its icon and name, this month's spending under it, and the limit (or "No budget") on the right. */
@Composable
private fun BudgetCategoryItem(
    row: BudgetCategoryRow,
    currencyCode: String,
    divider: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val stacked = LocalDensity.current.fontScale >= STACKED_FONT_SCALE
    val spent = if (row.spentMinor > 0) {
        stringResource(R.string.budgets_spent, MoneyText.amount(row.spentMinor, currencyCode))
    } else {
        stringResource(R.string.budgets_spent_nothing)
    }
    val limit: @Composable () -> Unit = {
        val budget = row.budget
        if (budget != null) {
            Text(MoneyText.amount(budget.limitMinor, budget.currencyCode), style = MaterialTheme.typography.titleMedium.tabularNumbers())
        } else {
            Text(stringResource(R.string.budgets_none), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    Column(modifier.fillMaxWidth()) {
        if (divider) HorizontalDivider(thickness = Dimens.hairline, color = MaterialTheme.colorScheme.outlineVariant)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button, onClick = onClick)
                .heightIn(min = 64.dp)
                .padding(vertical = Dimens.space8)
                .semantics(mergeDescendants = true) {},
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MoneyCategoryIcon(row.category.iconKey, row.category.colorHex)
            Spacer(Modifier.width(Dimens.space16))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    row.category.name,
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = if (stacked) Int.MAX_VALUE else 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(spent, style = MaterialTheme.typography.bodySmall.tabularNumbers(), color = MaterialTheme.colorScheme.onSurfaceVariant)
                // With large text the limit goes below, so neither is squeezed.
                if (stacked) limit()
            }
            if (!stacked) {
                Spacer(Modifier.width(Dimens.space12))
                limit()
            }
        }
    }
}

/** The monthly limit of one category: an amount in Money's currency, Save, and Remove for one that has a limit. */
@Composable
private fun BudgetDialog(
    row: BudgetCategoryRow,
    currencyCode: String,
    amount: String,
    error: Boolean,
    onAmountChange: (String) -> Unit,
    onSave: () -> Unit,
    onRemove: () -> Unit,
    onDismiss: () -> Unit,
) {
    val symbol = remember(currencyCode) { Money.currencyOrNull(currencyCode)?.symbol ?: currencyCode }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    val errorText = stringResource(R.string.money_amount_error)
    val hint = if (row.spentMinor > 0) {
        stringResource(R.string.budgets_spent, MoneyText.amount(row.spentMinor, currencyCode))
    } else {
        stringResource(R.string.budgets_spent_nothing)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(row.category.name) },
        text = {
            OutlinedTextField(
                value = amount,
                onValueChange = { typed -> onAmountChange(typed.filter { it.isDigit() || it == '.' || it == ',' }) },
                label = { Text(stringResource(R.string.budget_dialog_label)) },
                prefix = { Text(symbol) },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.tabularNumbers(),
                isError = error,
                supportingText = { Text(if (error) errorText else hint) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { onSave() }),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focus)
                    .semantics { if (error) error(errorText) },
            )
        },
        confirmButton = { TextButton(onClick = onSave) { Text(stringResource(R.string.action_save)) } },
        dismissButton = {
            Row {
                if (row.budget != null) TextButton(onClick = onRemove) { Text(stringResource(R.string.budget_remove)) }
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
            }
        },
    )
}

@ThemePreviews
@Composable
private fun BudgetCategoryItemPreview() {
    PreviewSurface {
        Column(Modifier.padding(Dimens.screenPadding)) {
            BudgetCategoryItem(
                row = BudgetCategoryRow(
                    category = MoneyCategory(id = 1, kind = MoneyKind.EXPENSE, name = "Food & dining", iconKey = "restaurant", colorHex = "#F57C00"),
                    budget = Budget(categoryId = 1, limitMinor = 800_000, currencyCode = "INR"),
                    spentMinor = 620_000,
                ),
                currencyCode = "INR",
                divider = false,
                onClick = {},
            )
            BudgetCategoryItem(
                row = BudgetCategoryRow(
                    category = MoneyCategory(id = 2, kind = MoneyKind.EXPENSE, name = "Groceries", iconKey = "cart", colorHex = "#43A047"),
                    budget = null,
                    spentMinor = 0,
                ),
                currencyCode = "INR",
                divider = true,
                onClick = {},
            )
        }
    }
}
