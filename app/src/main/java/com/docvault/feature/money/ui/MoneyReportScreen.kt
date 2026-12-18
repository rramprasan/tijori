package com.docvault.feature.money.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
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
import com.docvault.core.designsystem.component.RowsSkeleton
import com.docvault.core.designsystem.component.SnackbarKind
import com.docvault.core.designsystem.component.inkBand
import com.docvault.core.designsystem.component.rememberDocVaultTopBarScrollBehavior
import com.docvault.core.designsystem.component.showSnackbar
import com.docvault.core.designsystem.tabularNumbers
import com.docvault.feature.categories.ui.CategoryColors
import com.docvault.feature.money.domain.CategoryLine
import com.docvault.feature.money.domain.MoneyTotals
import com.docvault.feature.money.domain.MonthBar
import com.docvault.feature.money.domain.PersonLine
import com.docvault.feature.money.domain.ReportPeriod
import com.docvault.feature.money.domain.TransactionFilter
import com.docvault.feature.money.domain.TransactionKind
import com.docvault.feature.people.domain.Person
import com.docvault.feature.people.ui.PersonAvatar
import com.docvault.navigation.TransactionListRoute
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.abs

private const val CSV_MIME_TYPE = "text/csv"

/**
 * Money → Reports (section 17 part D). A month: In, Out and Left, every category and, with family
 * members, every person, each with its change from the month before in words. A year: its totals, In
 * and Out of each month as bars, and its categories. Either can be saved as a CSV file.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MoneyReportScreen(
    onBack: () -> Unit,
    onOpenList: (month: YearMonth, kind: TransactionKind?, categoryId: Long?, personId: Long?) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: MoneyReportViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val resources = LocalResources.current
    val createFile = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(CSV_MIME_TYPE), viewModel::onExportTargetPicked)
    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is MoneyReportEvent.Exported -> snackbarHostState.showSnackbar(
                    resources.getQuantityString(R.plurals.report_exported, event.entries, event.entries),
                    SnackbarKind.SUCCESS,
                )
                MoneyReportEvent.ExportFailed -> snackbarHostState.showSnackbar(resources.getString(R.string.report_export_failed), SnackbarKind.WARNING)
            }
        }
    }
    val scrollBehavior = rememberDocVaultTopBarScrollBehavior()
    Scaffold(
        modifier = modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = { DocVaultTopBar(title = stringResource(R.string.report_title), scrollBehavior = scrollBehavior, onBack = onBack) },
        snackbarHost = { DocVaultSnackbarHost(snackbarHostState) },
    ) { padding ->
        LoadingContent(
            loading = state.isLoading,
            skeleton = { RowsSkeleton(count = 6) },
            modifier = Modifier.fillMaxSize().padding(padding),
        ) {
            if (!state.enabled) {
                EmptyState(
                    icon = ImageVector.vectorResource(R.drawable.ic_payments),
                    title = stringResource(R.string.money_off_title),
                    body = stringResource(R.string.money_off_body),
                    modifier = Modifier.padding(top = 48.dp),
                )
            } else {
                ReportContent(state, viewModel, onOpenList, onExport = { createFile.launch(viewModel.suggestedFileName()) })
            }
        }
    }
}

@Composable
private fun ReportContent(
    state: MoneyReportUiState,
    viewModel: MoneyReportViewModel,
    onOpenList: (YearMonth, TransactionKind?, Long?, Long?) -> Unit,
    onExport: () -> Unit,
) {
    val edge = Modifier.padding(horizontal = Dimens.screenPadding)
    val period = state.period
    val isYear = period is ReportPeriod.Year
    val periodName = when (period) {
        is ReportPeriod.Month -> MoneyText.month(period.month)
        is ReportPeriod.Year -> MoneyText.year(period.year)
    }
    LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = Dimens.space24)) {
        item(key = "kind") { PeriodKind(isYear, viewModel::showMonth, viewModel::showYear, edge) }
        item(key = "period") {
            PeriodSwitcher(
                title = periodName,
                previousLabel = stringResource(if (isYear) R.string.report_year_previous else R.string.money_month_previous),
                nextLabel = stringResource(if (isYear) R.string.report_year_next else R.string.money_month_next),
                canGoForward = state.canGoForward,
                onPrevious = viewModel::previous,
                onNext = viewModel::next,
                modifier = Modifier.padding(horizontal = Dimens.space4),
            )
        }
        if (state.entryCount == 0) {
            item(key = "empty") {
                EmptyState(
                    icon = ImageVector.vectorResource(R.drawable.ic_money_chart),
                    title = stringResource(R.string.money_empty_title, periodName),
                    body = stringResource(R.string.report_empty_body),
                    modifier = Modifier.padding(top = Dimens.space24),
                )
            }
            return@LazyColumn
        }
        state.month?.let { report ->
            val before = report.month.minusMonths(1).takeIf { report.hasPrevious }
            item(key = "band") { ReportBand(report.totals, report.previous, before, state.currencyCode, edge.padding(top = Dimens.space8)) }
            categories(report.spending, TransactionKind.EXPENSE, before, state.currencyCode, edge) {
                onOpenList(report.month, TransactionKind.EXPENSE, it, null)
            }
            categories(report.income, TransactionKind.INCOME, before, state.currencyCode, edge) {
                onOpenList(report.month, TransactionKind.INCOME, it, null)
            }
            if (state.people.isNotEmpty()) {
                people(report.people, state.people, before, state.currencyCode, edge) {
                    onOpenList(report.month, null, null, it ?: TransactionListRoute.NO_PERSON)
                }
            }
        }
        state.year?.let { report ->
            item(key = "band") { ReportBand(report.totals, null, null, state.currencyCode, edge.padding(top = Dimens.space8)) }
            if (report.totals.incomeMinor > 0 || report.totals.expenseMinor > 0) {
                item(key = "chart_header") { MoneySectionHeader(stringResource(R.string.report_by_month), edge.padding(top = Dimens.space16)) }
                item(key = "chart") { YearChart(report.months, state.today, state.currencyCode, viewModel::openMonth, edge) }
            }
            // A list of entries shows one month, so a year's category has none to open.
            categories(report.spending, TransactionKind.EXPENSE, null, state.currencyCode, edge, onOpen = null)
            categories(report.income, TransactionKind.INCOME, null, state.currencyCode, edge, onOpen = null)
        }
        item(key = "export") { ExportSection(state.entryCount, periodName, onExport, edge.padding(top = Dimens.sectionGap)) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PeriodKind(isYear: Boolean, onShowMonth: () -> Unit, onShowYear: () -> Unit, modifier: Modifier = Modifier) {
    SingleChoiceSegmentedButtonRow(modifier.fillMaxWidth().padding(bottom = Dimens.space8)) {
        SegmentedButton(selected = !isYear, onClick = onShowMonth, shape = SegmentedButtonDefaults.itemShape(0, 2)) {
            Text(stringResource(R.string.report_month))
        }
        SegmentedButton(selected = isYear, onClick = onShowYear, shape = SegmentedButtonDefaults.itemShape(1, 2)) {
            Text(stringResource(R.string.report_year))
        }
    }
}

/** In, Out and Left on the navy band, each with its change from [before] (null = nothing to compare with). */
@Composable
private fun ReportBand(totals: MoneyTotals, previous: MoneyTotals?, before: YearMonth?, currencyCode: String, modifier: Modifier = Modifier) {
    val ink = LocalBrandColors.current.onInk
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .inkBand()
            .padding(Dimens.cardPadding),
        verticalArrangement = Arrangement.spacedBy(Dimens.space12),
    ) {
        listOf(
            Triple(R.string.money_in, totals.incomeMinor, previous?.incomeMinor),
            Triple(R.string.money_out, totals.expenseMinor, previous?.expenseMinor),
            Triple(R.string.money_left, totals.leftMinor, previous?.leftMinor),
        ).forEach { (label, minor, last) ->
            Column(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row {
                    Text(
                        stringResource(label),
                        style = MaterialTheme.typography.bodyLarge,
                        color = ink.copy(alpha = 0.85f),
                        modifier = Modifier.weight(1f).alignByBaseline(),
                    )
                    Text(
                        (if (minor < 0) "−" else "") + MoneyText.amount(abs(minor), currencyCode),
                        style = MaterialTheme.typography.titleLarge.tabularNumbers(),
                        color = ink,
                        modifier = Modifier.alignByBaseline(),
                    )
                }
                if (before != null && last != null) {
                    Text(
                        changeText(minor, last, before, currencyCode),
                        style = MaterialTheme.typography.bodySmall.tabularNumbers(),
                        color = ink.copy(alpha = 0.75f),
                        textAlign = TextAlign.End,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
        if (totals.otherCurrencyCount > 0) {
            Text(
                pluralStringResource(R.plurals.money_other_currency, totals.otherCurrencyCount, totals.otherCurrencyCount, currencyCode),
                style = MaterialTheme.typography.bodyMedium,
                color = ink.copy(alpha = 0.85f),
            )
        }
    }
}

/** "₹4,200 more than November", "less" or "Same as November". */
@Composable
private fun changeText(minor: Long, previousMinor: Long, before: YearMonth, currencyCode: String): String {
    val last = MoneyText.monthName(before)
    val amount = MoneyText.amount(abs(minor - previousMinor), currencyCode)
    return when {
        minor > previousMinor -> stringResource(R.string.money_compare_more, amount, last)
        minor < previousMinor -> stringResource(R.string.money_compare_less, amount, last)
        else -> stringResource(R.string.money_compare_same, last)
    }
}

/** As [changeText] for a line of a list, where what is new had nothing at all before. */
@Composable
private fun lineChangeText(
    minor: Long,
    previousMinor: Long,
    before: YearMonth,
    currencyCode: String,
    @StringRes noneBefore: Int = R.string.report_none_before,
): String =
    if (previousMinor == 0L) {
        stringResource(noneBefore, MoneyText.monthName(before))
    } else {
        changeText(minor, previousMinor, before, currencyCode)
    }

private fun LazyListScope.categories(
    lines: List<CategoryLine>,
    kind: TransactionKind,
    before: YearMonth?,
    currencyCode: String,
    modifier: Modifier,
    onOpen: ((categoryId: Long) -> Unit)?,
) {
    if (lines.isEmpty()) return
    val max = lines.maxOf { it.totalMinor }.coerceAtLeast(1)
    item(key = "header_$kind") {
        MoneySectionHeader(
            stringResource(if (kind == TransactionKind.EXPENSE) R.string.money_where_it_went else R.string.report_received),
            modifier.padding(top = Dimens.space16),
        )
    }
    lines.forEach { line ->
        item(key = "${kind}_${line.categoryId}") {
            AmountBarRow(
                name = line.name ?: stringResource(R.string.money_no_category),
                amount = MoneyText.amount(line.totalMinor, currencyCode),
                fraction = line.totalMinor.toFloat() / max,
                color = line.colorHex?.let(CategoryColors::parse) ?: MaterialTheme.colorScheme.outline,
                detail = before?.let { lineChangeText(line.totalMinor, line.previousMinor, it, currencyCode) },
                // Only used last month: this month's list would be empty.
                onClick = onOpen?.takeIf { line.totalMinor > 0 }?.let { open -> { open(line.categoryId ?: TransactionFilter.NO_CATEGORY) } },
                modifier = modifier,
            ) { MoneyCategoryIcon(line.iconKey, line.colorHex, size = 32.dp) }
        }
    }
}

private fun LazyListScope.people(
    lines: List<PersonLine>,
    people: List<Person>,
    before: YearMonth?,
    currencyCode: String,
    modifier: Modifier,
    onOpen: (personId: Long?) -> Unit,
) {
    if (lines.isEmpty()) return
    val max = lines.maxOf { it.spentMinor }.coerceAtLeast(1)
    item(key = "people_header") { MoneySectionHeader(stringResource(R.string.report_people), modifier.padding(top = Dimens.space16)) }
    lines.forEach { line ->
        item(key = "person_${line.personId}") {
            val person = people.firstOrNull { it.id == line.personId }
            val received = line.receivedMinor.takeIf { it > 0 }?.let { stringResource(R.string.report_person_received, MoneyText.amount(it, currencyCode)) }
            // Nothing spent in either month: there is no change to tell.
            val change = before?.takeIf { line.spentMinor > 0 || line.previousSpentMinor > 0 }
                ?.let { lineChangeText(line.spentMinor, line.previousSpentMinor, it, currencyCode, R.string.report_none_spent_before) }
            AmountBarRow(
                name = person?.name ?: line.name ?: stringResource(R.string.money_person_none),
                amount = MoneyText.amount(line.spentMinor, currencyCode),
                fraction = line.spentMinor.toFloat() / max,
                color = person?.let { CategoryColors.parse(it.colorHex) } ?: MaterialTheme.colorScheme.outline,
                detail = listOfNotNull(change, received).joinToString(" · ").ifEmpty { null },
                onClick = if (line.spentMinor > 0 || line.receivedMinor > 0) ({ onOpen(line.personId) }) else null,
                modifier = modifier,
            ) { if (person != null) PersonAvatar(person, size = 32.dp) else MoneyCategoryIcon("more", null, size = 32.dp) }
        }
    }
}

/** Says before the tap what the file holds, and that it leaves the vault unencrypted. */
@Composable
private fun ExportSection(entryCount: Int, periodName: String, onExport: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Dimens.space8)) {
        OutlinedButton(onClick = onExport, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.report_export)) }
        Text(
            pluralStringResource(R.plurals.report_export_note, entryCount, entryCount, periodName),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@ThemePreviews
@Composable
private fun MoneyReportPreview() {
    val totals = MoneyTotals(incomeMinor = 8_500_000, expenseMinor = 4_230_000, transactionCount = 20)
    PreviewSurface {
        Column(Modifier.padding(Dimens.screenPadding), verticalArrangement = Arrangement.spacedBy(Dimens.space16)) {
            ReportBand(totals, MoneyTotals(incomeMinor = 8_500_000, expenseMinor = 3_810_000), YearMonth.of(2026, 11), "INR")
            YearChart(
                months = (1..12).map { MonthBar(YearMonth.of(2026, it), 8_500_000, if (it > 10) 0 else 3_000_000L + it * 250_000) },
                today = LocalDate.of(2026, 12, 17),
                currencyCode = "INR",
                onOpenMonth = {},
            )
            ExportSection(20, "December 2026", onExport = {})
        }
    }
}
