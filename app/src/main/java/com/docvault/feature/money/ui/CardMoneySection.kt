package com.docvault.feature.money.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import com.docvault.R
import com.docvault.core.designsystem.Dimens
import com.docvault.core.designsystem.PreviewSurface
import com.docvault.core.designsystem.ThemePreviews
import com.docvault.core.designsystem.component.DateField
import com.docvault.core.designsystem.component.DocVaultBottomSheet
import com.docvault.core.designsystem.component.DocVaultSheetScope
import com.docvault.core.designsystem.component.LedgerSwitchRow
import com.docvault.core.designsystem.component.SheetPadding
import com.docvault.core.designsystem.numeralMedium
import com.docvault.core.designsystem.tabularNumbers
import com.docvault.core.designsystem.urgencyColors
import com.docvault.core.util.DateFormatting
import com.docvault.feature.documents.domain.ExpiryUrgency
import com.docvault.feature.money.domain.BilledCard
import com.docvault.feature.money.domain.CardBill
import com.docvault.feature.money.domain.CardMoney
import com.docvault.feature.money.domain.CardStatement
import com.docvault.feature.money.domain.DueStatus
import java.time.LocalDate

/** How many earlier bills a card's page lists before "Show more". */
private const val EARLIER_BILLS = 2

/**
 * A credit card's money on its page (section 17 part D): what was spent since the last statement, the
 * bill to pay, earlier ones, and whether paying the bill counts as spending. Without the card's
 * statement or due day there is nothing to work out, so it asks for them.
 */
@Composable
internal fun CardMoneySection(
    state: CardMoneyUiState,
    onMarkPaid: (CardBill) -> Unit,
    onEditStatement: (CardBill) -> Unit,
    onEditCard: () -> Unit,
    onPaymentIsSpending: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val money = state.money
    val bills = money.bills.asReversed()
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Dimens.space12)) {
        Card(
            shape = MaterialTheme.shapes.medium,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(Modifier.padding(Dimens.cardPadding), verticalArrangement = Arrangement.spacedBy(Dimens.space16)) {
                money.unbilledSince?.let { since ->
                    Column(Modifier.semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.spacedBy(Dimens.space4)) {
                        Text(
                            stringResource(R.string.card_unbilled),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(MoneyText.amount(money.unbilledMinor, money.currencyCode), style = MaterialTheme.typography.numeralMedium)
                        Text(
                            stringResource(R.string.card_unbilled_since, DateFormatting.format(since)),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (money.card.statementDay == null || money.card.dueDay == null) {
                    Column(verticalArrangement = Arrangement.spacedBy(Dimens.space8)) {
                        Text(
                            stringResource(if (money.card.statementDay == null) R.string.card_add_statement_day else R.string.card_add_due_day),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        FilledTonalButton(onClick = onEditCard) { Text(stringResource(R.string.card_add_days)) }
                    }
                }
                bills.firstOrNull()?.let { bill ->
                    HorizontalDivider(thickness = Dimens.hairline, color = MaterialTheme.colorScheme.outlineVariant)
                    Column(verticalArrangement = Arrangement.spacedBy(Dimens.space8)) {
                        BillTexts(bill, state.today, large = true)
                        BillButtons(bill, state.today, onMarkPaid, onEditStatement)
                    }
                }
            }
        }
        EarlierBills(bills.drop(1), state.today, onMarkPaid, onEditStatement)
        LedgerSwitchRow(
            title = stringResource(R.string.card_payment_is_spending),
            icon = painterResource(R.drawable.ic_payments),
            checked = money.card.paymentIsSpending,
            onCheckedChange = onPaymentIsSpending,
            summary = stringResource(R.string.card_payment_is_spending_hint),
        )
    }
}

private fun CardBill.isOpenOn(today: LocalDate): Boolean = statusOn(today).let { it == DueStatus.DUE || it == DueStatus.OVERDUE }

@Composable
private fun BillButtons(bill: CardBill, today: LocalDate, onMarkPaid: (CardBill) -> Unit, onEditStatement: (CardBill) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Dimens.space8)) {
        if (bill.needsAmount) {
            FilledTonalButton(onClick = { onEditStatement(bill) }) { Text(stringResource(R.string.card_bill_enter)) }
        } else {
            if (bill.isOpenOn(today)) {
                FilledTonalButton(onClick = { onMarkPaid(bill) }) { Text(stringResource(R.string.money_mark_paid)) }
            }
            OutlinedButton(onClick = { onEditStatement(bill) }) { Text(stringResource(R.string.card_bill_change)) }
        }
    }
}

/** "Statement of 12 Dec 2026", its amount, and where it stands ("₹5,000 left · Due on Sat, 2 Jan"). */
@Composable
private fun BillTexts(bill: CardBill, today: LocalDate, large: Boolean) {
    val status = bill.statusOn(today)
    Column(Modifier.semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.spacedBy(Dimens.space4)) {
        Text(
            stringResource(R.string.card_bill_statement_of, DateFormatting.format(bill.statementDate)),
            style = if (large) MaterialTheme.typography.labelLarge else MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        bill.statement?.takeIf { it.amountMinor > 0 }?.let { statement ->
            Text(
                MoneyText.amount(statement.amountMinor, statement.currencyCode),
                style = if (large) MaterialTheme.typography.numeralMedium else MaterialTheme.typography.bodyLarge.tabularNumbers(),
            )
        }
        Text(
            billStanding(bill, status, today),
            style = MaterialTheme.typography.bodyMedium.tabularNumbers(),
            color = if (status == DueStatus.OVERDUE) urgencyColors(ExpiryUrgency.EXPIRED).accent else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun billStanding(bill: CardBill, status: DueStatus, today: LocalDate): String {
    val day = MoneyText.day(bill.dueDate, today)
    return when (status) {
        DueStatus.PAID -> bill.lastPayment?.let { stringResource(R.string.card_bill_paid_on, MoneyText.day(it.date, today)) }.orEmpty()
        DueStatus.SKIPPED -> stringResource(if (bill.statement?.amountMinor == 0L) R.string.card_bill_nothing else R.string.card_bill_skipped)
        else -> {
            val due = when {
                status == DueStatus.OVERDUE -> stringResource(R.string.money_was_due, day)
                bill.dueDate == today -> stringResource(R.string.money_due_today)
                else -> stringResource(R.string.money_due_on, day)
            }
            val left = bill.leftMinor?.takeIf { bill.paidMinor > 0 }
                ?.let { stringResource(R.string.card_bill_left, MoneyText.amount(it, bill.statement?.currencyCode)) }
            listOfNotNull(left, due).joinToString(" · ")
        }
    }
}

@Composable
private fun EarlierBills(bills: List<CardBill>, today: LocalDate, onMarkPaid: (CardBill) -> Unit, onEditStatement: (CardBill) -> Unit) {
    if (bills.isEmpty()) return
    var expanded by rememberSaveable { mutableStateOf(false) }
    Column {
        MoneySectionHeader(stringResource(R.string.card_bills_earlier))
        (if (expanded) bills else bills.take(EARLIER_BILLS)).forEachIndexed { index, bill ->
            if (index > 0) HorizontalDivider(thickness = Dimens.hairline, color = MaterialTheme.colorScheme.outlineVariant)
            Column(Modifier.padding(vertical = Dimens.space8), verticalArrangement = Arrangement.spacedBy(Dimens.space8)) {
                BillTexts(bill, today, large = false)
                // Still to pay until the next statement's amount is typed.
                if (bill.isOpenOn(today)) BillButtons(bill, today, onMarkPaid, onEditStatement)
            }
        }
        val more = bills.size - EARLIER_BILLS
        if (more > 0) {
            TextButton(onClick = { expanded = !expanded }) {
                Text(if (expanded) stringResource(R.string.money_due_show_fewer) else pluralStringResource(R.plurals.money_due_show_more, more, more))
            }
        }
    }
}

/** The sheet that asks what a statement says: its amount and, when the bank moved it, the due date. */
@Composable
internal fun CardStatementHost(viewModel: CardStatementViewModel) {
    val sheet = viewModel.sheet ?: return
    val haptics = LocalHapticFeedback.current
    var sheetScope by remember { mutableStateOf<DocVaultSheetScope?>(null) }
    val currentScope by rememberUpdatedState(sheetScope)
    LaunchedEffect(viewModel) {
        viewModel.saved.collect {
            haptics.performHapticFeedback(HapticFeedbackType.Confirm)
            currentScope?.closeThen() ?: viewModel.close()
        }
    }
    DocVaultBottomSheet(onDismiss = viewModel::close, title = stringResource(R.string.card_bill_sheet_title)) {
        val scope = this
        sheetScope = scope
        StatementForm(sheet = sheet, viewModel = viewModel, onCancel = { scope.closeThen() })
    }
}

@Composable
private fun StatementForm(sheet: StatementSheet, viewModel: CardStatementViewModel, onCancel: () -> Unit) {
    val edge = Modifier.padding(horizontal = SheetPadding)
    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(Dimens.space12)) {
        Column(edge.semantics(mergeDescendants = true) {}) {
            Text(sheet.bill.card.title, style = MaterialTheme.typography.titleMedium)
            Text(
                stringResource(R.string.card_bill_statement_of, DateFormatting.format(sheet.bill.statementDate)),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        AmountField(
            value = sheet.amount,
            onValueChange = { value -> viewModel.update { it.copy(amount = value) } },
            label = stringResource(R.string.card_bill_total_due),
            currencyCode = sheet.currencyCode,
            error = if (StatementError.AMOUNT in sheet.errors) stringResource(R.string.card_bill_error_amount) else null,
            hint = if (sheet.recordedMinor > 0) {
                stringResource(R.string.card_bill_recorded, MoneyText.amount(sheet.recordedMinor, sheet.currencyCode))
            } else {
                stringResource(R.string.card_bill_amount_hint)
            },
        )
        Column(edge) {
            DateField(
                label = stringResource(R.string.card_bill_due_date),
                date = sheet.dueDate,
                onDateChange = { day -> viewModel.update { it.copy(dueDate = day) } },
                modifier = Modifier.fillMaxWidth(),
            )
            if (StatementError.DUE_DATE in sheet.errors) {
                FormError(
                    stringResource(
                        R.string.card_bill_error_due,
                        DateFormatting.format(sheet.bill.statementDate.plusDays(1)),
                        DateFormatting.format(sheet.lastDueDate),
                    ),
                )
            }
        }
        FlowRow(
            modifier = edge.fillMaxWidth().padding(top = Dimens.space4),
            horizontalArrangement = Arrangement.spacedBy(Dimens.space8, Alignment.End),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            if (sheet.isNew) {
                TextButton(onClick = viewModel::nothingToPay, enabled = !sheet.saving) { Text(stringResource(R.string.card_bill_nothing)) }
            } else {
                TextButton(onClick = onCancel) { Text(stringResource(R.string.action_cancel)) }
            }
            Button(onClick = viewModel::save, enabled = !sheet.saving) { Text(stringResource(R.string.action_save)) }
        }
    }
}

@ThemePreviews
@Composable
private fun CardMoneySectionPreview() {
    val today = LocalDate.of(2026, 12, 15)
    val card = BilledCard(documentId = 1, title = "HDFC Millennia", statementDay = 12, dueDay = 2)
    fun bill(day: LocalDate, amount: Long) =
        CardBill(card, day, day.plusDays(20), CardStatement(1, day, day.plusDays(20), amount, "INR"))
    PreviewSurface {
        CardMoneySection(
            state = CardMoneyUiState(
                CardMoney(
                    card = card,
                    bills = listOf(bill(LocalDate.of(2026, 11, 12), 0), bill(LocalDate.of(2026, 12, 12), 12_400_00)),
                    currencyCode = "INR",
                    unbilledMinor = 3_250_00,
                    unbilledSince = LocalDate.of(2026, 12, 12),
                ),
                today,
            ),
            onMarkPaid = {},
            onEditStatement = {},
            onEditCard = {},
            onPaymentIsSpending = {},
            modifier = Modifier.padding(Dimens.screenPadding),
        )
    }
}
