package com.docvault.feature.money.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.docvault.R
import com.docvault.core.designsystem.Dimens
import com.docvault.core.designsystem.PreviewSurface
import com.docvault.core.designsystem.ThemePreviews
import com.docvault.core.designsystem.numeralMedium
import com.docvault.core.designsystem.tabularNumbers
import com.docvault.core.util.DateFormatting
import com.docvault.feature.money.domain.LoanEvent
import com.docvault.feature.money.domain.LoanEventKind
import com.docvault.feature.money.domain.LoanInput
import com.docvault.feature.money.domain.LoanRecord
import com.docvault.feature.money.domain.LoanStep
import java.time.LocalDate

/** What the loan section's buttons do. */
internal class LoanSectionActions(
    val onMarkPaid: () -> Unit,
    val onSchedule: () -> Unit,
    val onAction: (LoanAction) -> Unit,
    val onUndo: (LoanEvent) -> Unit,
    val onReopen: () -> Unit,
)

/**
 * A loan on its document's page (section 17 part C): what is still owed and how far it is, the next
 * and last EMI, the interest so far and to come, then Schedule, Prepay, Rate changed and Close
 * loan, and what has changed since it started.
 */
@Composable
internal fun LoanDetailSection(state: LoanUiState, actions: LoanSectionActions, modifier: Modifier = Modifier) {
    val summary = state.loan ?: return
    val record = summary.record
    val loan = record.loan
    val progress = summary.progress
    val currency = loan.currencyCode
    val closed = loan.closedOn != null && loan.closedOn <= state.today
    val over = record.isOver(state.today)

    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Dimens.space12)) {
        Card(
            shape = MaterialTheme.shapes.medium,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(Modifier.padding(Dimens.cardPadding), verticalArrangement = Arrangement.spacedBy(Dimens.space16)) {
                Column(Modifier.semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.spacedBy(Dimens.space4)) {
                    Text(
                        text = when {
                            closed -> stringResource(R.string.loan_closed_on, DateFormatting.format(requireNotNull(loan.closedOn)))
                            over -> stringResource(R.string.loan_all_paid)
                            else -> stringResource(R.string.loan_still_owed)
                        },
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(MoneyText.amount(progress.owedMinor, currency), style = MaterialTheme.typography.numeralMedium)
                    LoanBar(if (closed) 1f else progress.fraction, Modifier.padding(vertical = Dimens.space4), height = 8.dp)
                    Text(
                        text = listOfNotNull(
                            // A closed loan has no EMIs left, so "18 of 18" would say nothing.
                            if (closed) null else emisPaidText(progress),
                            stringResource(loan.loanType.labelRes()),
                            stringResource(R.string.loan_rate_now, LoanInput.rateText(record.rateOn(state.today))),
                        ).joinToString(" · "),
                        style = MaterialTheme.typography.bodyMedium.tabularNumbers(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (summary.overdue > 0) OverdueEmis(summary.overdue)
                }
                LoanFacts(state, over)
            }
        }
        if (record.plan.neverEnds) {
            Text(
                stringResource(R.string.loan_never_ends),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
            )
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Dimens.space8)) {
            if (state.nextOpen != null) {
                FilledTonalButton(onClick = actions.onMarkPaid) {
                    Text(stringResource(R.string.loan_mark_paid, MoneyText.shortMonth(state.nextOpen.dueDate)))
                }
            }
            if (summary.installments.isNotEmpty()) {
                OutlinedButton(onClick = actions.onSchedule) { Text(stringResource(R.string.loan_schedule)) }
            }
            if (closed) {
                OutlinedButton(onClick = actions.onReopen) { Text(stringResource(R.string.loan_reopen)) }
            } else if (!over) {
                OutlinedButton(onClick = { actions.onAction(LoanAction.PREPAY) }) { Text(stringResource(R.string.loan_prepay)) }
                OutlinedButton(onClick = { actions.onAction(LoanAction.RATE) }) { Text(stringResource(R.string.loan_rate_changed)) }
                OutlinedButton(onClick = { actions.onAction(LoanAction.CLOSE) }) { Text(stringResource(R.string.loan_close)) }
            }
        }
        if (record.plan.steps.isNotEmpty()) {
            Column {
                record.plan.steps.asReversed().forEachIndexed { index, step ->
                    if (index > 0) HorizontalDivider(thickness = Dimens.hairline, color = MaterialTheme.colorScheme.outlineVariant)
                    StepRow(step, currency, onUndo = if (closed) null else ({ actions.onUndo(step.event) }))
                }
            }
        }
    }
}

/** The yearly rate on [day], in hundredths of a percent. */
internal fun LoanRecord.rateOn(day: LocalDate): Int =
    plan.steps.lastOrNull { it.event.kind == LoanEventKind.RATE_CHANGE && it.event.date <= day }?.event?.newRateBps ?: loan.annualRateBps

/** "Prepaid ₹50,000" or "New rate 8.25 %". */
@Composable
internal fun stepTitle(event: LoanEvent, currencyCode: String): String = when (event.kind) {
    LoanEventKind.PREPAYMENT -> stringResource(R.string.loan_step_prepaid, MoneyText.amount(event.amountMinor ?: 0, currencyCode))
    LoanEventKind.RATE_CHANGE -> stringResource(R.string.loan_step_rate, LoanInput.rateText(event.newRateBps ?: 0))
}

@Composable
private fun StepRow(step: LoanStep, currencyCode: String, onUndo: (() -> Unit)?) {
    val title = stepTitle(step.event, currencyCode)
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(vertical = Dimens.space8).semantics(mergeDescendants = true) {}) {
            Text(title, style = MaterialTheme.typography.bodyLarge.tabularNumbers())
            Text(
                stringResource(R.string.loan_step_then, DateFormatting.format(step.event.date), MoneyText.amount(step.emiMinor, currencyCode)),
                style = MaterialTheme.typography.bodySmall.tabularNumbers(),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (onUndo != null) {
            IconButton(onClick = onUndo) { Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.loan_step_remove, title)) }
        }
    }
}

private data class LoanFact(val label: String, val value: String)

@Composable
private fun LoanFacts(state: LoanUiState, over: Boolean) {
    val record = state.loan?.record ?: return
    val progress = state.loan.progress
    val currency = record.loan.currencyCode
    val facts = buildList {
        progress.next?.takeIf { !over }?.let { next ->
            add(
                LoanFact(
                    stringResource(R.string.loan_next_emi, DateFormatting.format(next.dueDate)),
                    MoneyText.amount(next.amountMinor, currency),
                ),
            )
        }
        state.loan.installments.lastOrNull()?.takeIf { !record.plan.neverEnds }?.let { last ->
            add(LoanFact(stringResource(R.string.loan_last_emi), MoneyText.shortMonth(last.dueDate)))
        }
        add(LoanFact(stringResource(R.string.loan_interest_paid), MoneyText.amount(progress.interestPaidMinor, currency)))
        if (!over) add(LoanFact(stringResource(R.string.loan_interest_left), MoneyText.amount(progress.interestLeftMinor, currency)))
        add(LoanFact(stringResource(R.string.loan_field_principal), MoneyText.amount(record.loan.principalMinor, currency)))
        record.accountName?.let { add(LoanFact(stringResource(R.string.loan_paid_from), it)) }
    }
    val columns = if (LocalDensity.current.fontScale >= STACKED_FONT_SCALE) 1 else 2
    Column(verticalArrangement = Arrangement.spacedBy(Dimens.space12)) {
        facts.chunked(columns).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(Dimens.space16)) {
                row.forEach { fact ->
                    Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(fact.label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(fact.value, style = MaterialTheme.typography.bodyLarge.tabularNumbers())
                    }
                }
                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@ThemePreviews
@Composable
private fun LoanDetailSectionPreview() {
    val record = previewLoan()
    val today = LocalDate.of(2026, 12, 15)
    PreviewSurface {
        LoanDetailSection(
            state = LoanUiState(isLoading = false, moneyEnabled = true, today = today, loan = LoanSummary(record, record.plan.progressOn(today))),
            actions = LoanSectionActions({}, {}, {}, {}, {}),
            modifier = Modifier.padding(Dimens.screenPadding),
        )
    }
}
