package com.docvault.feature.money.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.docvault.R
import com.docvault.core.designsystem.Dimens
import com.docvault.core.designsystem.PreviewSurface
import com.docvault.core.designsystem.ThemePreviews
import com.docvault.core.designsystem.component.DocVaultTopBar
import com.docvault.core.designsystem.component.EmptyState
import com.docvault.core.designsystem.component.LoadingContent
import com.docvault.core.designsystem.component.RowsSkeleton
import com.docvault.core.designsystem.component.rememberDocVaultTopBarScrollBehavior
import com.docvault.core.designsystem.tabularNumbers
import com.docvault.core.designsystem.urgencyColors
import com.docvault.core.util.DateFormatting
import com.docvault.feature.documents.domain.ExpiryUrgency
import com.docvault.feature.money.domain.LoanInstallment
import com.docvault.feature.money.domain.LoanPlan
import com.docvault.feature.money.domain.LoanStep
import java.time.LocalDate

/** The schedule opens with a few paid EMIs above the current month. */
private const val ROWS_BEFORE_CURRENT = 2

private sealed interface ScheduleRow {
    data class Emi(val installment: LoanInstallment) : ScheduleRow
    data class Change(val step: LoanStep) : ScheduleRow
}

/** The EMIs with the prepayments and new rates between them; on the same day the EMI comes first. */
private fun rowsOf(plan: LoanPlan, installments: List<LoanInstallment>): List<ScheduleRow> = buildList {
    val steps = ArrayDeque(plan.steps)
    for (emi in installments) {
        while (steps.isNotEmpty() && steps.first().event.date < emi.dueDate) add(ScheduleRow.Change(steps.removeFirst()))
        add(ScheduleRow.Emi(emi))
    }
    steps.forEach { add(ScheduleRow.Change(it)) }
}

/**
 * A loan's whole schedule (section 17 part C): month, EMI, principal, interest and what is owed
 * after it, with paid EMIs ticked. Opens at the current month. With large text each EMI takes a
 * few lines instead of a table row.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LoanScheduleScreen(onBack: () -> Unit, modifier: Modifier = Modifier, viewModel: LoanViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val scrollBehavior = rememberDocVaultTopBarScrollBehavior()
    Scaffold(
        modifier = modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = { DocVaultTopBar(title = stringResource(R.string.loan_schedule), scrollBehavior = scrollBehavior, onBack = onBack) },
    ) { padding ->
        LoadingContent(
            loading = state.isLoading,
            skeleton = { RowsSkeleton(count = 8) },
            modifier = Modifier.fillMaxSize().padding(padding),
        ) {
            // Deleted, or Money was turned off.
            if (state.loan == null) {
                EmptyState(
                    icon = Icons.Outlined.Info,
                    title = stringResource(R.string.detail_not_found_title),
                    body = stringResource(R.string.detail_not_found_body),
                    modifier = Modifier.padding(top = 48.dp),
                )
            } else {
                ScheduleList(state)
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ScheduleList(state: LoanUiState) {
    val record = state.loan?.record ?: return
    val rows = remember(state.loan) { rowsOf(record.plan, state.loan.installments) }
    val stacked = LocalDensity.current.fontScale >= STACKED_FONT_SCALE
    val start = remember {
        val current = rows.indexOfFirst { it is ScheduleRow.Emi && it.installment.dueDate >= state.today }
        (if (current < 0) rows.lastIndex else current - ROWS_BEFORE_CURRENT).coerceAtLeast(0)
    }
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = start)
    val edge = Modifier.padding(horizontal = Dimens.screenPadding)
    val currency = record.loan.currencyCode
    LazyColumn(state = listState, modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = Dimens.space24)) {
        if (!stacked) stickyHeader(key = "columns") { ColumnTitles() }
        rows.forEach { row ->
            when (row) {
                is ScheduleRow.Emi -> item(key = "emi_${row.installment.number}", contentType = "emi") {
                    val due = row.installment.dueDate
                    EmiRow(
                        emi = row.installment,
                        currencyCode = currency,
                        paid = (due <= state.today && due !in state.unpaidDates) || due in state.recordedDates,
                        overdue = due in state.unpaidDates && due < state.today,
                        stacked = stacked,
                        modifier = edge,
                    )
                }
                is ScheduleRow.Change -> item(key = "step_${row.step.event.id}", contentType = "step") {
                    Text(
                        text = listOf(DateFormatting.format(row.step.event.date), stepTitle(row.step.event, currency)).joinToString(" · "),
                        style = MaterialTheme.typography.labelLarge.tabularNumbers(),
                        color = MaterialTheme.colorScheme.primary,
                        modifier = edge.padding(vertical = Dimens.space12),
                    )
                }
            }
        }
    }
}

private const val MONTH_WEIGHT = 1.25f
private const val BALANCE_WEIGHT = 1.3f

@Composable
private fun ColumnTitles() {
    Column(Modifier.background(MaterialTheme.colorScheme.surface)) {
        Row(Modifier.padding(horizontal = Dimens.screenPadding, vertical = Dimens.space8), verticalAlignment = Alignment.Bottom) {
            Title(R.string.loan_column_month, MONTH_WEIGHT, TextAlign.Start)
            Title(R.string.loan_field_emi, 1f)
            Title(R.string.loan_column_principal, 1f)
            Title(R.string.loan_column_interest, 1f)
            Title(R.string.loan_column_balance, BALANCE_WEIGHT)
        }
        HorizontalDivider(thickness = Dimens.hairline, color = MaterialTheme.colorScheme.outlineVariant)
    }
}

@Composable
private fun RowScope.Title(text: Int, weight: Float, align: TextAlign = TextAlign.End) {
    Text(
        stringResource(text),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = align,
        modifier = Modifier.weight(weight),
    )
}

@Composable
private fun EmiRow(emi: LoanInstallment, currencyCode: String, paid: Boolean, overdue: Boolean, stacked: Boolean, modifier: Modifier = Modifier) {
    val month = MoneyText.shortMonth(emi.dueDate)
    val status = when {
        paid -> stringResource(R.string.loan_row_paid)
        overdue -> stringResource(R.string.loan_row_overdue)
        else -> null
    }
    val split = loanSplitText(emi.principalMinor, emi.interestMinor, currencyCode)
    val owed = stringResource(R.string.loan_owed_amount, MoneyText.amount(emi.balanceMinor, currencyCode))
    val amount = MoneyText.amount(emi.amountMinor, currencyCode)
    // Read as one sentence: five numbers in a row say nothing without their column.
    val spoken = listOfNotNull(month, status, amount, split, owed).joinToString(", ")
    Column(modifier.clearAndSetSemantics { contentDescription = spoken }) {
        Row(Modifier.fillMaxWidth().heightIn(min = 44.dp).padding(vertical = Dimens.space4), verticalAlignment = Alignment.CenterVertically) {
            if (stacked) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        MonthCell(month, paid, overdue, Modifier.weight(1f))
                        Text(amount, style = MaterialTheme.typography.bodyLarge.tabularNumbers())
                    }
                    Text(split, style = MaterialTheme.typography.bodySmall.tabularNumbers(), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(owed, style = MaterialTheme.typography.bodySmall.tabularNumbers(), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                MonthCell(month, paid, overdue, Modifier.weight(MONTH_WEIGHT))
                Cell(MoneyText.whole(emi.amountMinor, currencyCode), 1f)
                Cell(MoneyText.whole(emi.principalMinor, currencyCode), 1f)
                Cell(MoneyText.whole(emi.interestMinor, currencyCode), 1f)
                Cell(MoneyText.whole(emi.balanceMinor, currencyCode), BALANCE_WEIGHT, MaterialTheme.colorScheme.onSurface)
            }
        }
        HorizontalDivider(thickness = Dimens.hairline, color = MaterialTheme.colorScheme.outlineVariant)
    }
}

@Composable
private fun MonthCell(month: String, paid: Boolean, overdue: Boolean, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Dimens.space4)) {
        Box(Modifier.size(16.dp)) {
            if (paid) Icon(Icons.Filled.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        }
        Text(
            month,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = if (overdue) FontWeight.SemiBold else null,
            color = if (overdue) urgencyColors(ExpiryUrgency.EXPIRED).accent else MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun RowScope.Cell(text: String, weight: Float, color: Color = MaterialTheme.colorScheme.onSurfaceVariant) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall.tabularNumbers(),
        color = color,
        textAlign = TextAlign.End,
        maxLines = 1,
        softWrap = false,
        modifier = Modifier.weight(weight),
    )
}

@ThemePreviews
@Composable
private fun LoanSchedulePreview() {
    val record = previewLoan()
    val today = LocalDate.of(2026, 12, 15)
    PreviewSurface {
        Box(Modifier.heightIn(max = 480.dp)) {
            ScheduleList(LoanUiState(isLoading = false, today = today, loan = LoanSummary(record, record.plan.progressOn(today))))
        }
    }
}
