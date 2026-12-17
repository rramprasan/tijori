package com.docvault.feature.money.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.docvault.R
import com.docvault.core.designsystem.Dimens
import com.docvault.core.designsystem.PreviewSurface
import com.docvault.core.designsystem.ThemePreviews
import com.docvault.core.designsystem.tabularNumbers
import com.docvault.core.designsystem.urgencyColors
import com.docvault.feature.documents.domain.ExpiryUrgency
import com.docvault.feature.money.domain.BilledCard
import com.docvault.feature.money.domain.CardBill
import com.docvault.feature.money.domain.Commitment
import com.docvault.feature.money.domain.DueGroup
import com.docvault.feature.money.domain.DueStatus
import com.docvault.feature.money.domain.MoneyDue
import java.time.LocalDate

/** How many dues the Money tab lists before "Show more", so the month's summary stays near. */
private const val DUE_ROWS = 5

/** From this font scale on, a due's button and a bill's amount go under the text. */
internal const val STACKED_FONT_SCALE = 1.3f

/** What the rows of the Due list do. */
class DueActions(
    val onMarkPaid: (MoneyDue) -> Unit,
    val onSkip: (MoneyDue) -> Unit,
    val onEdit: (MoneyDue) -> Unit,
    /** The page of the loan or card it is about. */
    val onOpenDocument: (documentId: Long) -> Unit,
    /** Types or changes the amount of a card's statement (part D). */
    val onEditStatement: (CardBill) -> Unit,
    val onOpenBills: () -> Unit,
)

/**
 * The Money tab's Due list (section 17 part B, D172): overdue, this week and later this month,
 * the first five until [expanded]. With nothing to list, one row that opens Bills & subscriptions.
 * @param next the next due after the listed ones, for "Nothing due. Next: …".
 */
fun LazyListScope.dueList(
    dues: Map<DueGroup, List<MoneyDue>>,
    next: MoneyDue?,
    hasBills: Boolean,
    today: LocalDate,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    actions: DueActions,
    modifier: Modifier,
) {
    val total = dues.values.sumOf { it.size }
    if (total == 0) {
        item(key = "bills") {
            BillsTile(next = next, hasBills = hasBills, today = today, onClick = actions.onOpenBills, modifier = modifier.padding(vertical = Dimens.space8))
        }
        return
    }
    item(key = "due_header") {
        MoneySectionHeader(stringResource(R.string.money_due_title), modifier) {
            TextButton(onClick = actions.onOpenBills) { Text(stringResource(R.string.bills_see_all)) }
        }
    }
    var left = if (expanded) total else DUE_ROWS
    dues.forEach { (group, list) ->
        val shown = list.take(left)
        left -= shown.size
        if (shown.isEmpty()) return@forEach
        item(key = "due_$group") {
            Text(
                text = stringResource(group.labelRes()),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = modifier.fillMaxWidth().padding(vertical = Dimens.space4).semantics { heading() },
            )
        }
        shown.forEachIndexed { index, due ->
            item(key = "due_${due.commitment.id}_${due.cardBill?.statementDate ?: due.dueDate}") {
                DueRow(due = due, today = today, divider = index > 0, actions = actions, modifier = modifier.animateItem())
            }
        }
    }
    if (total > DUE_ROWS) {
        item(key = "due_more") {
            val more = total - DUE_ROWS
            TextButton(onClick = { onExpandedChange(!expanded) }, modifier = modifier) {
                Text(if (expanded) stringResource(R.string.money_due_show_fewer) else pluralStringResource(R.plurals.money_due_show_more, more, more))
            }
        }
    }
}

@StringRes
private fun DueGroup.labelRes(): Int = when (this) {
    DueGroup.OVERDUE -> R.string.money_due_group_overdue
    DueGroup.NEW_STATEMENT -> R.string.money_due_group_statement
    DueGroup.THIS_WEEK -> R.string.money_due_group_week
    DueGroup.LATER_THIS_MONTH -> R.string.money_due_group_month
    DueGroup.COMING_UP -> R.string.money_due_group_coming
}

/** "Due tomorrow", "Due on Sat, 20 Dec", "Was due on Sat, 5 Dec" or "Auto-debit on Sat, 20 Dec". */
@Composable
fun dueWhen(due: MoneyDue, today: LocalDate): String {
    val day = MoneyText.day(due.dueDate, today)
    val tomorrow = today.plusDays(1)
    return when {
        due.status == DueStatus.AUTO_DEBIT -> when (due.dueDate) {
            today -> stringResource(R.string.money_debit_today)
            tomorrow -> stringResource(R.string.money_debit_tomorrow)
            else -> stringResource(R.string.money_debit_on, day)
        }
        due.dueDate < today -> stringResource(R.string.money_was_due, day)
        due.dueDate == today -> stringResource(R.string.money_due_today)
        due.dueDate == tomorrow -> stringResource(R.string.money_due_tomorrow)
        else -> stringResource(R.string.money_due_on, day)
    }
}

/** "₹499", or "Varies": an estimate is never shown as the amount (D164). */
@Composable
fun billAmount(bill: Commitment): String =
    bill.fixedAmountMinor?.let { MoneyText.amount(it, bill.currencyCode) } ?: stringResource(R.string.bills_varies)

/**
 * One due: the bill or loan, amount · when · person, Mark paid, and a menu with Skip this time and Edit
 * bill. An auto-debit records itself, so it has only the menu. A card statement that is new asks for
 * its amount instead (part D).
 */
@Composable
private fun DueRow(due: MoneyDue, today: LocalDate, divider: Boolean, actions: DueActions, modifier: Modifier = Modifier) {
    val bill = due.commitment
    val overdueColor = urgencyColors(ExpiryUrgency.EXPIRED).accent
    val whenText = dueWhen(due, today)
    val cardBill = due.cardBill
    val amount = when {
        cardBill == null -> billAmount(bill)
        // Under "New card statement" the date is enough; an overdue one is among other dues.
        cardBill.needsAmount -> stringResource(R.string.card_bill_statement_of, MoneyText.day(cardBill.statementDate, today))
            .takeIf { due.status == DueStatus.OVERDUE }
        cardBill.paidMinor > 0 -> stringResource(R.string.card_bill_left, billAmount(bill))
        else -> billAmount(bill)
    }
    val stacked = LocalDensity.current.fontScale >= STACKED_FONT_SCALE
    Column(modifier.fillMaxWidth()) {
        if (divider) HorizontalDivider(thickness = Dimens.hairline, color = MaterialTheme.colorScheme.outlineVariant)
        Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(vertical = Dimens.space8), verticalAlignment = Alignment.CenterVertically) {
            MoneyCategoryIcon(bill.categoryIconKey, bill.categoryColorHex)
            Spacer(Modifier.width(Dimens.space12))
            Column(
                Modifier.weight(1f).semantics(mergeDescendants = true) {},
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(bill.title, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(
                    text = buildAnnotatedString {
                        amount?.let { append("$it · ") }
                        if (due.status == DueStatus.OVERDUE) withStyle(SpanStyle(color = overdueColor)) { append(whenText) } else append(whenText)
                        bill.personName?.let { append(" · $it") }
                    },
                    style = MaterialTheme.typography.bodyMedium.tabularNumbers(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (due.isOpen && !stacked) DueButton(due, actions, Modifier.padding(start = Dimens.space8))
            DueMenu(due, actions)
        }
        if (due.isOpen && stacked) DueButton(due, actions, Modifier.padding(start = 52.dp, bottom = Dimens.space8))
    }
}

/** Mark paid, or Enter amount for a new card statement. */
@Composable
private fun DueButton(due: MoneyDue, actions: DueActions, modifier: Modifier = Modifier) {
    due.cardBill?.takeIf { it.needsAmount }?.let { bill ->
        val spoken = stringResource(R.string.card_bill_enter_spoken, due.commitment.title)
        FilledTonalButton(
            onClick = { actions.onEditStatement(bill) },
            modifier = modifier.semantics { contentDescription = spoken },
        ) { Text(stringResource(R.string.card_bill_enter)) }
        return
    }
    val spoken = stringResource(R.string.money_mark_paid_spoken, due.commitment.title)
    FilledTonalButton(
        onClick = { actions.onMarkPaid(due) },
        modifier = modifier.semantics { contentDescription = spoken },
    ) { Text(stringResource(R.string.money_mark_paid)) }
}

@Composable
private fun DueMenu(due: MoneyDue, actions: DueActions) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) {
            Icon(Icons.Filled.MoreVert, contentDescription = stringResource(R.string.bills_more, due.commitment.title))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            // An EMI can't be skipped, and it is the loan that can be edited.
            due.loanDocumentId?.let { documentId ->
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.loan_open)) },
                    onClick = {
                        open = false
                        actions.onOpenDocument(documentId)
                    },
                )
                return@DropdownMenu
            }
            DropdownMenuItem(
                text = { Text(stringResource(if (due.needsAmount) R.string.card_bill_nothing else R.string.money_skip_due)) },
                onClick = {
                    open = false
                    actions.onSkip(due)
                },
            )
            due.cardBill?.let { bill ->
                if (!bill.needsAmount) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.card_bill_change)) },
                        onClick = {
                            open = false
                            actions.onEditStatement(bill)
                        },
                    )
                }
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.card_open)) },
                    onClick = {
                        open = false
                        actions.onOpenDocument(bill.card.documentId)
                    },
                )
                return@DropdownMenu
            }
            DropdownMenuItem(
                text = { Text(stringResource(R.string.bills_edit)) },
                onClick = {
                    open = false
                    actions.onEdit(due)
                },
            )
        }
    }
}

/** Opens Bills & subscriptions when nothing is listed as due: what comes next, or what it is for. */
@Composable
private fun BillsTile(next: MoneyDue?, hasBills: Boolean, today: LocalDate, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.heightIn(min = 64.dp).padding(horizontal = Dimens.cardPadding, vertical = Dimens.space12),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painterResource(R.drawable.ic_money_repeat),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(24.dp),
            )
            Spacer(Modifier.width(Dimens.space16))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(stringResource(R.string.bills_title), style = MaterialTheme.typography.bodyLarge)
                Text(
                    text = when {
                        next != null -> stringResource(R.string.bills_nothing_due_next, next.commitment.title, MoneyText.day(next.dueDate, today))
                        hasBills -> stringResource(R.string.bills_nothing_due)
                        else -> stringResource(R.string.bills_none_hint)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@ThemePreviews
@Composable
private fun DueRowsPreview() {
    val today = LocalDate.of(2026, 12, 15)
    fun bill(id: Long, title: String, amount: Long?, person: String? = null) = Commitment(
        id = id, title = title, amountMinor = amount, isVariable = amount == null, currencyCode = "INR", anchorDate = today,
        categoryIconKey = "bolt", categoryColorHex = "#F57C00", personName = person,
    )
    val actions = DueActions({}, {}, {}, {}, {}, {})
    val card = BilledCard(documentId = 4, title = "HDFC Millennia", statementDay = 12, dueDay = 2)
    val statement = CardBill(card, statementDate = today.minusDays(3), dueDate = today.plusDays(18))
    PreviewSurface {
        Column(Modifier.padding(Dimens.screenPadding)) {
            DueRow(MoneyDue(bill(1, "Electricity", null), today.minusDays(5), DueStatus.OVERDUE), today, false, actions)
            DueRow(MoneyDue(bill(2, "School fees", 1_200_000, "Riya"), today.plusDays(1), DueStatus.DUE), today, true, actions)
            DueRow(MoneyDue(bill(3, "SIP", 500_000), today.plusDays(5), DueStatus.AUTO_DEBIT), today, true, actions)
            DueRow(MoneyDue(bill(-4, "HDFC Millennia", null), statement.dueDate, DueStatus.DUE, cardBill = statement), today, true, actions)
            BillsTile(next = null, hasBills = false, today = today, onClick = {}, modifier = Modifier.padding(top = Dimens.space16))
        }
    }
}
