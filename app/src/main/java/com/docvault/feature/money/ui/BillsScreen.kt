package com.docvault.feature.money.ui

import androidx.annotation.StringRes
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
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
import com.docvault.core.designsystem.component.ConfirmDialog
import com.docvault.core.designsystem.component.DocVaultTopBar
import com.docvault.core.designsystem.component.EmptyState
import com.docvault.core.designsystem.component.LoadingContent
import com.docvault.core.designsystem.component.RollingText
import com.docvault.core.designsystem.component.RowsSkeleton
import com.docvault.core.designsystem.component.inkBand
import com.docvault.core.designsystem.component.rememberDocVaultTopBarScrollBehavior
import com.docvault.core.designsystem.component.rememberRollDirection
import com.docvault.core.designsystem.numeralMedium
import com.docvault.core.designsystem.tabularNumbers
import com.docvault.core.designsystem.urgencyColors
import com.docvault.feature.documents.domain.ExpiryUrgency
import com.docvault.feature.money.domain.BillTotal
import com.docvault.feature.money.domain.Commitment
import com.docvault.feature.money.domain.MoneyDue
import com.docvault.feature.reminders.ui.AskNotificationPermissionOnce
import com.docvault.feature.reminders.ui.NotificationsOffBanner
import com.docvault.feature.reminders.ui.rememberNotificationAccess
import java.time.LocalDate

/** Room under the list for the FAB. */
private val FabClearance = 88.dp

/**
 * Money → Bills & subscriptions (section 17 part B): what they cost in a month, then every bill
 * with its next due and amount, the paused and ended ones last. Tap one to edit it; its menu has
 * Pause / Resume, Undo skip and Delete.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BillsScreen(
    onBack: () -> Unit,
    onOpenDocument: (Long) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: BillsViewModel = hiltViewModel(),
    editor: BillEditorViewModel = hiltViewModel(key = "bills_editor"),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val permissionAsked by viewModel.notificationPermissionAsked.collectAsStateWithLifecycle()
    val notificationAccess = rememberNotificationAccess(permissionAsked, viewModel::onNotificationPermissionAsked)
    val hasActive = state.rows[BillGroup.ACTIVE].orEmpty().isNotEmpty()
    AskNotificationPermissionOnce(notificationAccess, hasReminders = hasActive)
    LifecycleResumeEffect(viewModel) {
        viewModel.refresh()
        onPauseOrDispose { }
    }

    val scrollBehavior = rememberDocVaultTopBarScrollBehavior()
    val edge = Modifier.padding(horizontal = Dimens.screenPadding)
    Scaffold(
        modifier = modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = { DocVaultTopBar(title = stringResource(R.string.bills_title), scrollBehavior = scrollBehavior, onBack = onBack) },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { editor.add() },
                // Described by its icon: Material leaves the text of an extended FAB out for TalkBack.
                icon = { Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.bills_add)) },
                text = { Text(stringResource(R.string.bills_add)) },
            )
        },
    ) { padding ->
        LoadingContent(
            loading = state.isLoading,
            skeleton = { RowsSkeleton(count = 4) },
            modifier = Modifier.fillMaxSize().padding(padding),
        ) {
            LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = FabClearance)) {
                if (state.rows.isEmpty()) {
                    item(key = "empty") {
                        EmptyState(
                            icon = ImageVector.vectorResource(R.drawable.ic_money_repeat),
                            title = stringResource(R.string.bills_empty_title),
                            body = stringResource(R.string.bills_empty_body),
                            modifier = Modifier.padding(top = Dimens.space24),
                        )
                    }
                    return@LazyColumn
                }
                if (hasActive && !notificationAccess.canPost) {
                    item(key = "notifications_off") {
                        NotificationsOffBanner(
                            onTurnOn = notificationAccess::turnOn,
                            body = stringResource(R.string.bills_notifications_off),
                            modifier = edge.padding(bottom = Dimens.space12),
                        )
                    }
                }
                // With nothing to add up (all of them vary) a total of 0 would be wrong.
                if (state.total.count > state.total.unknownCount) {
                    item(key = "total") { TotalBand(state.total, state.currencyCode, state.totalIsSpread, edge) }
                }
                state.rows.forEach { (group, rows) ->
                    item(key = "group_$group") {
                        MoneySectionHeader(stringResource(group.labelRes()), edge.padding(top = Dimens.space16))
                    }
                    rows.forEachIndexed { index, row ->
                        item(key = "bill_${row.bill.id}") {
                            BillRowItem(
                                row = row,
                                today = state.today,
                                divider = index > 0,
                                onEdit = { editor.edit(row.bill.id) },
                                onActive = { active -> viewModel.setActive(row.bill, active) },
                                onUndoSkip = viewModel::undoSkip,
                                onDelete = { viewModel.requestDelete(row.bill) },
                                modifier = Modifier.animateItem(),
                            )
                        }
                    }
                }
            }
        }
    }

    state.pendingDelete?.let { bill ->
        ConfirmDialog(
            title = stringResource(R.string.bills_delete_title, bill.title),
            text = stringResource(R.string.bills_delete_body),
            confirmLabel = stringResource(R.string.action_delete),
            destructive = true,
            onConfirm = viewModel::confirmDelete,
            onDismiss = viewModel::dismissDelete,
        )
    }
    BillEditorHost(editor, onOpenDocument = onOpenDocument)
}

@StringRes
private fun BillGroup.labelRes(): Int = when (this) {
    BillGroup.ACTIVE -> R.string.bills_group_active
    BillGroup.PAUSED -> R.string.bills_group_paused
    BillGroup.ENDED -> R.string.bills_group_ended
}

/** "Bills a month ₹8,240" on the navy band, with what it spreads or leaves out said under it. */
@Composable
private fun TotalBand(total: BillTotal, currencyCode: String, spread: Boolean, modifier: Modifier = Modifier) {
    val ink = LocalBrandColors.current.onInk
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .inkBand()
            .padding(horizontal = Dimens.cardPadding, vertical = Dimens.space16)
            .semantics(mergeDescendants = true) {},
        verticalArrangement = Arrangement.spacedBy(Dimens.space4),
    ) {
        Text(stringResource(R.string.bills_total), style = MaterialTheme.typography.labelMedium, color = ink.copy(alpha = 0.75f))
        RollingText(
            text = MoneyText.amount(total.knownMinor, currencyCode),
            rollUp = rememberRollDirection(total.knownMinor),
            style = MaterialTheme.typography.numeralMedium.tabularNumbers(),
            color = ink,
        )
        listOfNotNull(
            stringResource(R.string.bills_total_spread).takeIf { spread },
            pluralStringResource(R.plurals.bills_total_unknown, total.unknownCount, total.unknownCount).takeIf { total.unknownCount > 0 },
        ).forEach { Text(it, style = MaterialTheme.typography.bodyMedium, color = ink.copy(alpha = 0.85f)) }
    }
}

/** A bill: its name, when it is next due (or overdue, paused, ended), person, amount and how often. */
@Composable
private fun BillRowItem(
    row: BillRow,
    today: LocalDate,
    divider: Boolean,
    onEdit: () -> Unit,
    onActive: (Boolean) -> Unit,
    onUndoSkip: (MoneyDue) -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val bill = row.bill
    val isOverdue = row.overdue.isNotEmpty()
    val stacked = LocalDensity.current.fontScale >= STACKED_FONT_SCALE
    val status = when {
        row.group == BillGroup.PAUSED -> stringResource(R.string.bills_paused)
        isOverdue -> pluralStringResource(
            R.plurals.bills_overdue,
            row.overdue.size,
            row.overdue.size,
            MoneyText.day(row.overdue.first().dueDate, today),
        )
        row.next != null -> dueWhen(row.next, today)
        bill.endDate != null -> stringResource(R.string.bills_ended_on, MoneyText.day(bill.endDate, today))
        else -> null
    }
    Column(modifier.fillMaxWidth().padding(horizontal = Dimens.screenPadding)) {
        if (divider) HorizontalDivider(thickness = Dimens.hairline, color = MaterialTheme.colorScheme.outlineVariant)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(MaterialTheme.shapes.small)
                    .clickable(onClickLabel = stringResource(R.string.bills_edit), role = Role.Button, onClick = onEdit)
                    .heightIn(min = 64.dp)
                    .padding(vertical = Dimens.space8),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MoneyCategoryIcon(bill.categoryIconKey, bill.categoryColorHex)
                Spacer(Modifier.width(Dimens.space12))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(bill.title, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(
                        text = listOfNotNull(status, bill.personName).joinToString(" · "),
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (isOverdue) urgencyColors(ExpiryUrgency.EXPIRED).accent else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (stacked) AmountAndFrequency(bill)
                }
                if (!stacked) {
                    Spacer(Modifier.width(Dimens.space8))
                    Column(horizontalAlignment = Alignment.End) { AmountAndFrequency(bill) }
                }
            }
            BillMenu(row, today, onEdit, onActive, onUndoSkip, onDelete)
        }
    }
}

@Composable
private fun AmountAndFrequency(bill: Commitment) {
    Text(billAmount(bill), style = MaterialTheme.typography.titleMedium.tabularNumbers())
    Text(
        stringResource(bill.frequency.labelRes()),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun BillMenu(
    row: BillRow,
    today: LocalDate,
    onEdit: () -> Unit,
    onActive: (Boolean) -> Unit,
    onUndoSkip: (MoneyDue) -> Unit,
    onDelete: () -> Unit,
) {
    var open by remember { mutableStateOf(false) }

    @Composable
    fun Action(text: String, onClick: () -> Unit) = DropdownMenuItem(
        text = { Text(text) },
        onClick = {
            open = false
            onClick()
        },
    )
    Box {
        IconButton(onClick = { open = true }) {
            Icon(Icons.Filled.MoreVert, contentDescription = stringResource(R.string.bills_more, row.bill.title))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            Action(stringResource(R.string.bills_edit), onEdit)
            when (row.group) {
                BillGroup.ACTIVE -> Action(stringResource(R.string.bills_pause)) { onActive(false) }
                BillGroup.PAUSED -> Action(stringResource(R.string.bills_resume)) { onActive(true) }
                BillGroup.ENDED -> Unit
            }
            row.skipped?.let { due ->
                Action(stringResource(R.string.bills_undo_skip, MoneyText.day(due.dueDate, today))) { onUndoSkip(due) }
            }
            Action(stringResource(R.string.action_delete), onDelete)
        }
    }
}

@ThemePreviews
@Composable
private fun BillsPreview() {
    val today = LocalDate.of(2026, 12, 15)
    PreviewSurface {
        Column {
            TotalBand(BillTotal(knownMinor = 824_000, count = 5, unknownCount = 1), "INR", spread = true, Modifier.padding(Dimens.screenPadding))
            BillRowItem(
                row = BillRow(
                    Commitment(id = 1, title = "Netflix", amountMinor = 49_900, currencyCode = "INR", anchorDate = today, isActive = false),
                    BillGroup.PAUSED,
                ),
                today = today, divider = false, onEdit = {}, onActive = {}, onUndoSkip = {}, onDelete = {},
            )
        }
    }
}
