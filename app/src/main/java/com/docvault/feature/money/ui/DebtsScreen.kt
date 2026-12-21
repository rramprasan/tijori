package com.docvault.feature.money.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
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
import com.docvault.core.designsystem.LocalBrandColors
import com.docvault.core.designsystem.PreviewSurface
import com.docvault.core.designsystem.ThemePreviews
import com.docvault.core.designsystem.component.DocVaultSnackbarHost
import com.docvault.core.designsystem.component.DocVaultTopBar
import com.docvault.core.designsystem.component.EmptyState
import com.docvault.core.designsystem.component.LoadingContent
import com.docvault.core.designsystem.component.RollingText
import com.docvault.core.designsystem.component.RowsSkeleton
import com.docvault.core.designsystem.component.SnackbarKind
import com.docvault.core.designsystem.component.inkBand
import com.docvault.core.designsystem.component.rememberDocVaultTopBarScrollBehavior
import com.docvault.core.designsystem.component.rememberRollDirection
import com.docvault.core.designsystem.component.showSnackbar
import com.docvault.core.designsystem.numeralMedium
import com.docvault.core.designsystem.tabularNumbers
import com.docvault.core.designsystem.urgencyColors
import com.docvault.core.util.Money
import com.docvault.feature.documents.domain.ExpiryUrgency
import com.docvault.feature.money.domain.Debt
import com.docvault.feature.money.domain.DebtDirection
import com.docvault.feature.money.domain.DebtTotals
import com.docvault.feature.money.domain.Debts
import com.docvault.feature.reminders.ui.AskNotificationPermissionOnce
import com.docvault.feature.reminders.ui.NotificationsOffBanner
import com.docvault.feature.reminders.ui.rememberNotificationAccess
import java.time.LocalDate

/** Room under the list for the FAB. */
private val FabClearance = 88.dp

/**
 * Money → Lend & borrow (section 17 part D): what is owed each way on the navy band, then "Owed to
 * you", "You owe" and "Settled". Tap one to edit it; its menu has Got back / Paid back, Settle,
 * Reopen and Delete.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DebtsScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: DebtsViewModel = hiltViewModel(),
    editor: DebtEditorViewModel = hiltViewModel(key = "debts_editor"),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val permissionAsked by viewModel.notificationPermissionAsked.collectAsStateWithLifecycle()
    val notificationAccess = rememberNotificationAccess(permissionAsked, viewModel::onNotificationPermissionAsked)
    AskNotificationPermissionOnce(notificationAccess, hasReminders = state.hasReminders)
    LifecycleResumeEffect(viewModel) {
        viewModel.refresh()
        onPauseOrDispose { }
    }
    val snackbarHostState = remember { SnackbarHostState() }
    val resources = LocalResources.current
    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            val (message, before) = when (event) {
                is DebtsEvent.Settled -> resources.getString(R.string.debt_settled_message, event.before.name) to event.before
                is DebtsEvent.Deleted -> resources.getString(R.string.debt_deleted_message, event.debt.name) to event.debt
            }
            val result = snackbarHostState.showSnackbar(
                message = message,
                kind = SnackbarKind.UNDO,
                actionLabel = resources.getString(R.string.action_undo),
                duration = SnackbarDuration.Long,
            )
            if (result == SnackbarResult.ActionPerformed) viewModel.putBack(before)
        }
    }
    // The debt whose repayment is being typed, and the text (Compose state, as D180).
    var repaying by rememberSaveable { mutableStateOf<Long?>(null) }
    var amount by rememberSaveable { mutableStateOf("") }
    var repayError by rememberSaveable { mutableStateOf<RepayResult?>(null) }

    val scrollBehavior = rememberDocVaultTopBarScrollBehavior()
    val edge = Modifier.padding(horizontal = Dimens.screenPadding)
    val actions = DebtActions(
        onEdit = { editor.edit(it.id) },
        onRepay = { debt ->
            repaying = debt.id
            amount = Money.toInput(debt.leftMinor, debt.currencyCode)
            repayError = null
        },
        onSettle = viewModel::settle,
        onReopen = viewModel::reopen,
        onDelete = viewModel::delete,
    )
    Scaffold(
        modifier = modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = { DocVaultTopBar(title = stringResource(R.string.debts_title), scrollBehavior = scrollBehavior, onBack = onBack) },
        snackbarHost = { DocVaultSnackbarHost(snackbarHostState) },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { editor.add() },
                // Described by its icon: Material leaves the text of an extended FAB out for TalkBack.
                icon = { Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.debts_add_description)) },
                text = { Text(stringResource(R.string.debts_add)) },
            )
        },
    ) { padding ->
        LoadingContent(
            loading = state.isLoading,
            skeleton = { RowsSkeleton(count = 4) },
            modifier = Modifier.fillMaxSize().padding(padding),
        ) {
            LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = FabClearance)) {
                if (state.isEmpty) {
                    item(key = "empty") {
                        EmptyState(
                            icon = ImageVector.vectorResource(R.drawable.ic_money_wallet),
                            title = stringResource(R.string.debts_empty_title),
                            body = stringResource(R.string.debts_empty_body),
                            actionLabel = stringResource(R.string.debts_add_description),
                            onAction = { editor.add() },
                            modifier = Modifier.padding(top = Dimens.space24),
                        )
                    }
                    return@LazyColumn
                }
                if (state.hasReminders && !notificationAccess.canPost) {
                    item(key = "notifications_off") {
                        NotificationsOffBanner(
                            onTurnOn = notificationAccess::turnOn,
                            body = stringResource(R.string.debts_notifications_off),
                            modifier = edge.padding(bottom = Dimens.space12),
                        )
                    }
                }
                if (!state.totals.isEmpty || state.totals.otherCurrencyCount > 0) {
                    item(key = "totals") { DebtTotalsBand(state.totals, state.currencyCode, edge) }
                }
                debtGroup(R.string.debts_owed_to_you, "lent", state.owedToYou, state.today, actions, edge)
                debtGroup(R.string.debts_you_owe, "borrowed", state.youOwe, state.today, actions, edge)
                debtGroup(R.string.debts_settled, "settled", state.settled, state.today, actions, edge)
            }
        }
    }

    val debt = (state.owedToYou + state.youOwe).firstOrNull { it.id == repaying }
    if (repaying != null && debt != null) {
        RepayDialog(
            debt = debt,
            amount = amount,
            error = repayError,
            onAmountChange = {
                amount = it
                repayError = null
            },
            onSave = {
                val result = viewModel.repay(debt, amount)
                if (result == RepayResult.SAVED) repaying = null else repayError = result
            },
            onDismiss = { repaying = null },
        )
    }
    DebtEditorHost(editor)
}

/** What a row's menu does. */
private class DebtActions(
    val onEdit: (Debt) -> Unit,
    val onRepay: (Debt) -> Unit,
    val onSettle: (Debt) -> Unit,
    val onReopen: (Debt) -> Unit,
    val onDelete: (Debt) -> Unit,
)

private fun LazyListScope.debtGroup(
    title: Int,
    key: String,
    debts: List<Debt>,
    today: LocalDate,
    actions: DebtActions,
    modifier: Modifier,
) {
    if (debts.isEmpty()) return
    item(key = "group_$key") {
        MoneySectionHeader(stringResource(title), modifier.padding(top = Dimens.space16))
    }
    debts.forEachIndexed { index, debt ->
        item(key = "debt_${debt.id}") {
            DebtRow(debt, today, divider = index > 0, actions = actions, modifier = Modifier.animateItem())
        }
    }
}

/** "Owed to you ₹5,000" and "You owe ₹2,000" on the navy band, with those in another currency said under them. */
@Composable
private fun DebtTotalsBand(totals: DebtTotals, currencyCode: String, modifier: Modifier = Modifier) {
    val ink = LocalBrandColors.current.onInk
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .inkBand()
            .padding(horizontal = Dimens.cardPadding, vertical = Dimens.space16),
        verticalArrangement = Arrangement.spacedBy(Dimens.space12),
    ) {
        listOf(
            stringResource(R.string.debts_owed_to_you) to totals.owedToYouMinor,
            stringResource(R.string.debts_you_owe) to totals.youOweMinor,
        ).forEach { (label, minor) ->
            val text = MoneyText.amount(minor, currencyCode)
            Row(
                modifier = Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = "$label $text" },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(label, style = MaterialTheme.typography.labelLarge, color = ink.copy(alpha = 0.75f), modifier = Modifier.weight(1f))
                RollingText(
                    text = text,
                    rollUp = rememberRollDirection(minor),
                    style = MaterialTheme.typography.numeralMedium.tabularNumbers(),
                    color = ink,
                )
            }
        }
        if (totals.otherCurrencyCount > 0) {
            Text(
                pluralStringResource(R.plurals.debts_other_currency, totals.otherCurrencyCount, totals.otherCurrencyCount, currencyCode),
                style = MaterialTheme.typography.bodyMedium,
                color = ink.copy(alpha = 0.85f),
            )
        }
    }
}

/**
 * What a debt's second line says: when the reminder is (in the urgency color once its day has
 * come, and in words), else when it was lent or borrowed; what came back; and the note.
 * Settled: when, and what wasn't paid back.
 */
@Composable
internal fun debtStatus(debt: Debt, today: LocalDate): String {
    val currency = debt.currencyCode
    val parts = buildList {
        if (debt.settledOn != null) {
            add(stringResource(R.string.debt_settled_on, MoneyText.day(debt.settledOn, today)))
            if (debt.leftMinor > 0) add(stringResource(R.string.debt_not_back, MoneyText.amount(debt.leftMinor, currency)))
        } else {
            val remind = debt.remindOn
            add(
                when {
                    remind == null -> stringResource(
                        if (debt.direction == DebtDirection.LENT) R.string.debt_lent_on else R.string.debt_borrowed_on,
                        MoneyText.day(debt.date, today),
                    )
                    remind == today -> stringResource(R.string.debt_reminder_today)
                    remind < today -> stringResource(R.string.debt_reminder_was, MoneyText.day(remind, today))
                    else -> stringResource(R.string.debt_reminder_on, MoneyText.day(remind, today))
                },
            )
            if (debt.repaidMinor > 0) {
                add(
                    stringResource(
                        if (debt.direction == DebtDirection.LENT) R.string.debt_got_back_part else R.string.debt_paid_back_part,
                        MoneyText.amount(debt.repaidMinor, currency),
                    ),
                )
            }
        }
        debt.note?.let(::add)
    }
    return parts.joinToString(" · ")
}

/** A debt: the name, its status, and on the right what is left (and of how much). */
@Composable
private fun DebtRow(debt: Debt, today: LocalDate, divider: Boolean, actions: DebtActions, modifier: Modifier = Modifier) {
    val stacked = LocalDensity.current.fontScale >= STACKED_FONT_SCALE
    val due = debt.isDue(today)
    val amount: @Composable () -> Unit = {
        // Open: what is still owed. Settled: what it was.
        val shown = if (debt.isSettled) debt.amountMinor else debt.leftMinor
        Text(
            MoneyText.amount(shown, debt.currencyCode),
            style = MaterialTheme.typography.titleMedium.tabularNumbers(),
            color = if (debt.isSettled) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
        )
        if (!debt.isSettled && debt.repaidMinor > 0) {
            Text(
                stringResource(R.string.debt_of, MoneyText.amount(debt.amountMinor, debt.currencyCode)),
                style = MaterialTheme.typography.bodySmall.tabularNumbers(),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    Column(modifier.fillMaxWidth().padding(horizontal = Dimens.screenPadding)) {
        if (divider) HorizontalDivider(thickness = Dimens.hairline, color = MaterialTheme.colorScheme.outlineVariant)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(MaterialTheme.shapes.small)
                    .clickable(onClickLabel = stringResource(R.string.action_edit), role = Role.Button) { actions.onEdit(debt) }
                    .heightIn(min = 64.dp)
                    .padding(vertical = Dimens.space8),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(debt.name, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(
                        text = debtStatus(debt, today),
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (due) urgencyColors(ExpiryUrgency.WITHIN_7_DAYS).accent else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (stacked) amount()
                }
                if (!stacked) {
                    Spacer(Modifier.width(Dimens.space8))
                    Column(horizontalAlignment = Alignment.End) { amount() }
                }
            }
            DebtMenu(debt, actions)
        }
    }
}

@Composable
private fun DebtMenu(debt: Debt, actions: DebtActions) {
    var open by remember { mutableStateOf(false) }

    @Composable
    fun Action(text: String, onClick: (Debt) -> Unit) = DropdownMenuItem(
        text = { Text(text) },
        onClick = {
            open = false
            onClick(debt)
        },
    )
    Box {
        IconButton(onClick = { open = true }) {
            Icon(Icons.Filled.MoreVert, contentDescription = stringResource(R.string.debt_more, debt.name))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            Action(stringResource(R.string.action_edit), actions.onEdit)
            if (!debt.isSettled) {
                Action(stringResource(if (debt.direction == DebtDirection.LENT) R.string.debt_got_back else R.string.debt_paid_back), actions.onRepay)
                Action(stringResource(R.string.debt_settle), actions.onSettle)
            } else if (Debts.canReopen(debt)) {
                Action(stringResource(R.string.debt_reopen), actions.onReopen)
            }
            Action(stringResource(R.string.action_delete), actions.onDelete)
        }
    }
}

/** "Got back from Ravi" / "Paid back to Priya": an amount, at most what is left. */
@Composable
private fun RepayDialog(
    debt: Debt,
    amount: String,
    error: RepayResult?,
    onAmountChange: (String) -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit,
) {
    val currency = debt.currencyCode
    val symbol = remember(currency) { Money.currencyOrNull(currency)?.symbol ?: currency }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    val left = MoneyText.amount(debt.leftMinor, currency)
    val errorText = when (error) {
        RepayResult.EMPTY -> stringResource(R.string.money_amount_error)
        RepayResult.TOO_MUCH -> stringResource(R.string.debt_repay_error_more, left)
        else -> null
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(stringResource(if (debt.direction == DebtDirection.LENT) R.string.debt_repay_title_lent else R.string.debt_repay_title_borrowed, debt.name))
        },
        text = {
            OutlinedTextField(
                value = amount,
                onValueChange = { typed -> onAmountChange(typed.filter { it.isDigit() || it == '.' || it == ',' }) },
                label = { Text(stringResource(R.string.money_amount)) },
                prefix = { Text(symbol) },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.tabularNumbers(),
                isError = errorText != null,
                supportingText = { Text(errorText ?: stringResource(R.string.debt_left, left)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { onSave() }),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focus)
                    .semantics { errorText?.let { error(it) } },
            )
        },
        confirmButton = { TextButton(onClick = onSave) { Text(stringResource(R.string.action_save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

@ThemePreviews
@Composable
private fun DebtRowsPreview() {
    val today = LocalDate.of(2026, 12, 21)
    val actions = DebtActions({}, {}, {}, {}, {})
    PreviewSurface {
        Column {
            DebtTotalsBand(DebtTotals(owedToYouMinor = 300_000, owedToYouCount = 1, youOweMinor = 200_000, youOweCount = 1), "INR", Modifier.padding(Dimens.screenPadding))
            DebtRow(
                Debt(id = 1, direction = DebtDirection.LENT, name = "Ravi", amountMinor = 500_000, repaidMinor = 200_000, currencyCode = "INR", date = today.minusDays(18), remindOn = today.minusDays(1)),
                today, divider = false, actions = actions,
            )
            DebtRow(
                Debt(id = 2, direction = DebtDirection.BORROWED, name = "Priya", amountMinor = 200_000, currencyCode = "INR", date = today.minusDays(4), note = "Concert tickets"),
                today, divider = true, actions = actions,
            )
        }
    }
}
