package com.docvault.feature.money.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.List
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Color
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
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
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
import com.docvault.core.designsystem.component.INK_LINE_ALPHA
import com.docvault.core.designsystem.component.LoadingContent
import com.docvault.core.designsystem.component.RollingText
import com.docvault.core.designsystem.component.RowsSkeleton
import com.docvault.core.designsystem.component.SnackbarKind
import com.docvault.core.designsystem.component.inkBand
import com.docvault.core.designsystem.component.rememberDocVaultTopBarScrollBehavior
import com.docvault.core.designsystem.component.rememberRollDirection
import com.docvault.core.designsystem.component.showSnackbar
import com.docvault.core.designsystem.tabularNumbers
import com.docvault.core.designsystem.urgencyColors
import com.docvault.feature.documents.domain.ExpiryUrgency
import com.docvault.feature.categories.ui.CategoryColors
import com.docvault.feature.money.domain.BillTotal
import com.docvault.feature.money.domain.BudgetProgress
import com.docvault.feature.money.domain.Debt
import com.docvault.feature.money.domain.DebtDirection
import com.docvault.feature.money.domain.DebtTotals
import com.docvault.feature.money.domain.MoneyTotals
import com.docvault.feature.money.domain.TransactionFilter
import com.docvault.feature.money.domain.TransactionKind
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.abs

/** What a summary column loses to its padding and divider. */
private val StatInset = 16.dp

/** How many of the month's transactions the tab lists before "See all". */
private const val RECENT_ROWS = 10

/** Room under the list for the FAB. */
private val FabClearance = 88.dp

/**
 * The Money tab (section 17): what is due (part B; it stays the same in every month, so a bill's
 * notification always leads to it), the loans that still run (part C), `‹ month ›`, the In · Out · Left summary on the navy band
 * with the change from last month in words, "Where it went" (top five categories, then Other) and
 * the month's latest transactions by day. Add opens quick add.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MoneyScreen(
    onOpenTransaction: (Long) -> Unit,
    onOpenList: (month: YearMonth, kind: TransactionKind?, categoryId: Long?) -> Unit,
    onOpenDocument: (Long) -> Unit,
    onOpenBills: () -> Unit,
    onOpenBudgets: () -> Unit,
    onOpenDebts: () -> Unit,
    onOpenReport: (YearMonth) -> Unit,
    onAddLoan: (categoryId: Long) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: MoneyViewModel = hiltViewModel(),
    quickAdd: QuickAddViewModel = hiltViewModel(key = "money_quick_add"),
    billEditor: BillEditorViewModel = hiltViewModel(key = "money_bill_editor"),
    statementSheet: CardStatementViewModel = hiltViewModel(key = "money_statement"),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val resources = LocalResources.current
    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is MoneyEvent.DueSkipped -> {
                    val result = snackbarHostState.showSnackbar(
                        message = resources.getString(
                            if (event.due.needsAmount) R.string.card_bill_nothing_done else R.string.money_due_skipped,
                            event.due.commitment.title,
                        ),
                        kind = SnackbarKind.UNDO,
                        actionLabel = resources.getString(R.string.action_undo),
                        duration = SnackbarDuration.Long,
                    )
                    if (result == SnackbarResult.ActionPerformed) viewModel.undoSkip(event.due)
                }
            }
        }
    }
    LifecycleResumeEffect(viewModel) {
        viewModel.refresh()
        onPauseOrDispose { }
    }
    val scrollBehavior = rememberDocVaultTopBarScrollBehavior()
    Scaffold(
        modifier = modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            DocVaultTopBar(
                title = stringResource(R.string.money_title),
                scrollBehavior = scrollBehavior,
                actions = {
                    if (state.enabled) {
                        IconButton(onClick = onOpenBills) {
                            Icon(ImageVector.vectorResource(R.drawable.ic_money_repeat), contentDescription = stringResource(R.string.bills_title))
                        }
                        IconButton(onClick = { onOpenReport(state.month) }) {
                            Icon(ImageVector.vectorResource(R.drawable.ic_money_chart), contentDescription = stringResource(R.string.report_title))
                        }
                        IconButton(onClick = { onOpenList(state.month, null, null) }) {
                            Icon(Icons.AutoMirrored.Outlined.List, contentDescription = stringResource(R.string.money_all_transactions))
                        }
                    }
                },
            )
        },
        snackbarHost = { DocVaultSnackbarHost(snackbarHostState) },
        floatingActionButton = {
            if (state.enabled) {
                ExtendedFloatingActionButton(
                    onClick = { quickAdd.open() },
                    // Described by its icon: Material leaves the text of an extended FAB out for TalkBack.
                    icon = { Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.money_add_title)) },
                    text = { Text(stringResource(R.string.money_add)) },
                )
            }
        },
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
                    actionLabel = stringResource(R.string.money_turn_on),
                    onAction = viewModel::turnOn,
                    modifier = Modifier.padding(top = 48.dp),
                )
            } else {
                MoneyContent(
                    state = state,
                    onPrevious = viewModel::previousMonth,
                    onNext = viewModel::nextMonth,
                    onOpenTransaction = onOpenTransaction,
                    onOpenList = onOpenList,
                    onAdd = { quickAdd.open() },
                    dueActions = DueActions(
                        onMarkPaid = { quickAdd.open(QuickAddRequest(due = it.toRef())) },
                        onSkip = viewModel::skip,
                        onEdit = { billEditor.edit(it.commitment.id) },
                        onOpenDocument = onOpenDocument,
                        onEditStatement = statementSheet::open,
                        onOpenBills = onOpenBills,
                    ),
                    onOpenReport = { onOpenReport(state.month) },
                    onOpenLoan = onOpenDocument,
                    onAddLoan = { state.loansCategoryId?.let(onAddLoan) },
                    onOpenBudgets = onOpenBudgets,
                    onOpenDebts = onOpenDebts,
                )
            }
        }
    }
    QuickAddHost(quickAdd, onOpenDocument = onOpenDocument)
    BillEditorHost(billEditor, onOpenDocument = onOpenDocument)
    CardStatementHost(statementSheet)
}

@Composable
private fun MoneyContent(
    state: MoneyUiState,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onOpenTransaction: (Long) -> Unit,
    onOpenList: (YearMonth, TransactionKind?, Long?) -> Unit,
    onAdd: () -> Unit,
    dueActions: DueActions,
    onOpenReport: () -> Unit,
    onOpenLoan: (Long) -> Unit,
    onAddLoan: () -> Unit,
    onOpenBudgets: () -> Unit,
    onOpenDebts: () -> Unit,
) {
    val edge = Modifier.padding(horizontal = Dimens.screenPadding)
    var allDues by rememberSaveable { mutableStateOf(false) }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = FabClearance),
    ) {
        dueList(
            dues = state.dues,
            next = state.nextDue,
            hasBills = state.hasBills,
            today = state.today,
            expanded = allDues,
            onExpandedChange = { allDues = it },
            actions = dueActions,
            modifier = edge,
        )
        if (state.loans.isNotEmpty()) {
            item(key = "loans_header") {
                MoneySectionHeader(stringResource(R.string.loans_title), edge.padding(top = Dimens.space8)) {
                    TextButton(onClick = onAddLoan) { Text(stringResource(R.string.loan_add)) }
                }
            }
            state.loans.forEachIndexed { index, loan ->
                item(key = "loan_${loan.record.loan.documentId}") {
                    LoanRow(loan, onClick = { onOpenLoan(loan.record.loan.documentId) }, divider = index > 0, modifier = edge)
                }
            }
        }
        // Like loans, what is owed doesn't belong to a month (D236).
        if (!state.debtTotals.isEmpty || state.dueDebts.isNotEmpty()) {
            item(key = "debts_header") {
                MoneySectionHeader(stringResource(R.string.debts_title), edge.padding(top = Dimens.space8)) {
                    TextButton(onClick = onOpenDebts) { Text(stringResource(R.string.action_see_all)) }
                }
            }
            item(key = "debts") {
                DebtsSummary(state.debtTotals, state.dueDebts, state.currencyCode, state.today, onOpenDebts, edge)
            }
        }
        item(key = "month") {
            MonthSwitcher(
                month = state.month,
                canGoForward = state.canGoForward,
                onPrevious = onPrevious,
                onNext = onNext,
                modifier = Modifier.padding(horizontal = Dimens.space4),
            )
        }
        item(key = "summary") {
            SummaryBand(
                totals = state.totals,
                previous = state.previousTotals,
                month = state.month,
                currencyCode = state.currencyCode,
                // What the EMIs are now: it says nothing about an earlier month.
                emis = state.emiTotal.takeIf { !state.canGoForward },
                modifier = edge.padding(top = Dimens.space8),
            )
        }
        if (state.transactions.isEmpty()) {
            item(key = "empty") {
                EmptyState(
                    icon = ImageVector.vectorResource(R.drawable.ic_payments),
                    title = stringResource(R.string.money_empty_title, MoneyText.monthName(state.month)),
                    body = stringResource(R.string.money_empty_body),
                    actionLabel = stringResource(R.string.money_add),
                    onAction = onAdd,
                    modifier = Modifier.padding(top = Dimens.space24),
                )
            }
            loansTile(state, onAddLoan, edge)
            budgetsTile(state, onOpenBudgets, edge)
            debtsTile(state, onOpenDebts, edge)
            return@LazyColumn
        }
        if (state.budgets.isNotEmpty()) {
            item(key = "budgets_header") {
                MoneySectionHeader(stringResource(R.string.budgets_title), edge.padding(top = Dimens.space16)) {
                    TextButton(onClick = onOpenBudgets) { Text(stringResource(R.string.action_edit)) }
                }
            }
            item(key = "budgets_bars") {
                BudgetBars(
                    budgets = state.budgets,
                    onOpen = { onOpenList(state.month, TransactionKind.EXPENSE, it.budget.categoryId) },
                    modifier = edge,
                )
            }
        }
        if (state.whereItWent.isNotEmpty()) {
            item(key = "where_header") {
                MoneySectionHeader(stringResource(R.string.money_where_it_went), edge.padding(top = Dimens.space16)) {
                    TextButton(onClick = onOpenReport) { Text(stringResource(R.string.report_open)) }
                }
            }
            item(key = "where_bars") {
                WhereItWent(
                    bars = state.whereItWent,
                    currencyCode = state.currencyCode,
                    onOpen = { bar ->
                        onOpenList(state.month, TransactionKind.EXPENSE, if (bar.isOther) null else bar.categoryId ?: TransactionFilter.NO_CATEGORY)
                    },
                    modifier = edge,
                )
            }
        }
        item(key = "recent_header") {
            MoneySectionHeader(stringResource(R.string.money_recent), edge.padding(top = Dimens.space16)) {
                TextButton(onClick = { onOpenList(state.month, null, null) }) { Text(stringResource(R.string.action_see_all)) }
            }
        }
        val shown = state.transactions.take(RECENT_ROWS)
        shown.groupBy { it.date }.forEach { (date, transactions) ->
            item(key = "day_$date") { DayHeader(date, state.today, edge) }
            transactions.forEachIndexed { index, transaction ->
                item(key = "tx_${transaction.id}") {
                    TransactionRow(
                        transaction = transaction,
                        onClick = { onOpenTransaction(transaction.id) },
                        divider = index > 0,
                        modifier = edge,
                    )
                }
            }
        }
        loansTile(state, onAddLoan, edge)
        budgetsTile(state, onOpenBudgets, edge)
        debtsTile(state, onOpenDebts, edge)
    }
}

/** Without anything lent or borrowed still open: what lend & borrow is for, at the bottom of the current month. */
private fun LazyListScope.debtsTile(state: MoneyUiState, onOpen: () -> Unit, modifier: Modifier) {
    if (state.hasOpenDebts || state.canGoForward) return
    val tileAbove = (state.loans.isEmpty() && state.loansCategoryId != null) || !state.hasBudgets
    item(key = "debts_tile") {
        MoneyTile(
            icon = ImageVector.vectorResource(R.drawable.ic_money_wallet),
            title = stringResource(R.string.debt_tile_title),
            body = stringResource(R.string.debt_tile_body),
            onClick = onOpen,
            modifier = modifier.padding(top = if (tileAbove) Dimens.space8 else Dimens.space24),
        )
    }
}

/**
 * "Owed to you ₹5,000" and "You owe ₹2,000", then each debt whose remind day has come ("Ask Ravi
 * for ₹3,000", in words and the urgency color). Every row opens Lend & borrow.
 */
@Composable
private fun DebtsSummary(
    totals: DebtTotals,
    due: List<Debt>,
    currencyCode: String,
    today: LocalDate,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val lines = listOfNotNull(
        stringResource(R.string.debts_tab_owed, MoneyText.amount(totals.owedToYouMinor, currencyCode)).takeIf { totals.owedToYouCount > 0 },
        stringResource(R.string.debts_tab_owe, MoneyText.amount(totals.youOweMinor, currencyCode)).takeIf { totals.youOweCount > 0 },
    )
    Column(modifier.fillMaxWidth()) {
        if (lines.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.small)
                    .clickable(role = Role.Button, onClick = onOpen)
                    .heightIn(min = 56.dp)
                    .padding(vertical = Dimens.space8)
                    .semantics(mergeDescendants = true) {},
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    ImageVector.vectorResource(R.drawable.ic_money_wallet),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(24.dp),
                )
                Spacer(Modifier.width(Dimens.space16))
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    lines.forEach { Text(it, style = MaterialTheme.typography.bodyLarge.tabularNumbers()) }
                }
            }
        }
        val dueColor = urgencyColors(ExpiryUrgency.WITHIN_7_DAYS).accent
        due.forEachIndexed { index, debt ->
            if (index > 0 || lines.isNotEmpty()) HorizontalDivider(thickness = Dimens.hairline, color = MaterialTheme.colorScheme.outlineVariant)
            val left = MoneyText.amount(debt.leftMinor, debt.currencyCode)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.small)
                    .clickable(role = Role.Button, onClick = onOpen)
                    .heightIn(min = 56.dp)
                    .padding(vertical = Dimens.space8)
                    .semantics(mergeDescendants = true) {},
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    stringResource(
                        if (debt.direction == DebtDirection.LENT) R.string.debt_ask_title else R.string.debt_pay_title,
                        debt.name,
                        left,
                    ),
                    style = MaterialTheme.typography.bodyLarge.tabularNumbers(),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(debtStatus(debt, today), style = MaterialTheme.typography.bodyMedium, color = dueColor)
            }
        }
    }
}

/** Without a budget: what budgets are for, at the bottom of the current month. */
private fun LazyListScope.budgetsTile(state: MoneyUiState, onOpen: () -> Unit, modifier: Modifier) {
    if (state.hasBudgets || state.canGoForward) return
    item(key = "budgets_tile") {
        MoneyTile(
            icon = ImageVector.vectorResource(R.drawable.ic_money_budget),
            title = stringResource(R.string.budget_tile_title),
            body = stringResource(R.string.budget_tile_body),
            onClick = onOpen,
            modifier = modifier.padding(top = if (state.loans.isEmpty() && state.loansCategoryId != null) Dimens.space8 else Dimens.space24),
        )
    }
}

/**
 * Each budget as "Food & dining ₹6,200 of ₹8,000" with its bar, and under it what is left, or
 * that it is reached or by how much it is over, in words (the color only adds to it). Tap one for
 * the category's entries.
 */
@Composable
private fun BudgetBars(budgets: List<BudgetProgress>, onOpen: (BudgetProgress) -> Unit, modifier: Modifier = Modifier) {
    val reachedColor = urgencyColors(ExpiryUrgency.EXPIRED).accent
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Dimens.space4)) {
        budgets.forEach { progress ->
            val budget = progress.budget
            val currency = budget.currencyCode
            AmountBarRow(
                name = budget.categoryName,
                amount = stringResource(
                    R.string.budget_of,
                    MoneyText.amount(progress.spentMinor, currency),
                    MoneyText.amount(budget.limitMinor, currency),
                ),
                fraction = progress.fraction,
                color = if (progress.isReached) reachedColor else budget.categoryColorHex?.let(CategoryColors::parse) ?: MaterialTheme.colorScheme.outline,
                onClick = { onOpen(progress) },
                detail = when {
                    progress.overMinor > 0 -> stringResource(R.string.budget_over, MoneyText.amount(progress.overMinor, currency))
                    progress.isReached -> stringResource(R.string.budget_reached)
                    else -> stringResource(R.string.budget_left, MoneyText.amount(progress.leftMinor, currency))
                },
                detailColor = if (progress.isReached) reachedColor else Color.Unspecified,
            ) { MoneyCategoryIcon(budget.categoryIconKey, budget.categoryColorHex, size = 32.dp) }
        }
    }
}

/** Without a loan: what Loans is for, under everything else, as most people open Money for the month. */
private fun LazyListScope.loansTile(state: MoneyUiState, onAdd: () -> Unit, modifier: Modifier) {
    if (state.loans.isNotEmpty() || state.loansCategoryId == null) return
    item(key = "loans_tile") { LoansTile(onClick = onAdd, modifier = modifier.padding(top = Dimens.space24)) }
}

/**
 * In · Out · Left on the navy band (section 16 ink), the numbers rolling when they change, and
 * under them how this month's spending compares with last month's, in words.
 */
@Composable
private fun SummaryBand(
    totals: MoneyTotals,
    previous: MoneyTotals,
    month: YearMonth,
    currencyCode: String,
    modifier: Modifier = Modifier,
    emis: BillTotal? = null,
) {
    val brand = LocalBrandColors.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .inkBand()
            .padding(horizontal = Dimens.cardPadding, vertical = Dimens.space16),
        verticalArrangement = Arrangement.spacedBy(Dimens.space12),
    ) {
        val stats = listOf(
            Triple(stringResource(R.string.money_in), totals.incomeMinor, MoneyText.amount(totals.incomeMinor, currencyCode)),
            Triple(stringResource(R.string.money_out), totals.expenseMinor, MoneyText.amount(totals.expenseMinor, currencyCode)),
            Triple(
                stringResource(R.string.money_left),
                totals.leftMinor,
                (if (totals.leftMinor < 0) "−" else "") + MoneyText.amount(abs(totals.leftMinor), currencyCode),
            ),
        )
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            // An amount is never cut off: when one doesn't fit its column (large font or a long
            // amount), the three become rows.
            val measurer = rememberTextMeasurer()
            val style = statAmountStyle()
            val columnWidth = constraints.maxWidth / stats.size - with(LocalDensity.current) { StatInset.roundToPx() }
            if (stats.all { (_, _, text) -> measurer.measure(text, style, maxLines = 1).size.width <= columnWidth }) {
                Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
                    stats.forEachIndexed { index, (label, minor, text) ->
                        if (index > 0) StatDivider()
                        Column(
                            modifier = Modifier.weight(1f).statSemantics(label, text),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            StatLabel(label)
                            StatAmount(text, minor)
                        }
                    }
                }
            } else {
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Dimens.space4)) {
                    stats.forEach { (label, minor, text) ->
                        Row(
                            modifier = Modifier.fillMaxWidth().statSemantics(label, text),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            StatLabel(label, Modifier.weight(1f))
                            StatAmount(text, minor)
                        }
                    }
                }
            }
        }
        comparison(totals, previous, month, currencyCode)?.let { text ->
            Text(text, style = MaterialTheme.typography.bodyMedium, color = brand.onInk.copy(alpha = 0.85f), modifier = Modifier.padding(horizontal = Dimens.space4))
        }
        if (emis != null && emis.knownMinor > 0) {
            val amount = MoneyText.amount(emis.knownMinor, currencyCode)
            Text(
                text = stringResource(if (emis.unknownCount > 0) R.string.loans_emi_total_least else R.string.loans_emi_total, amount),
                style = MaterialTheme.typography.bodyMedium.tabularNumbers(),
                color = brand.onInk.copy(alpha = 0.85f),
                modifier = Modifier.padding(horizontal = Dimens.space4),
            )
        }
        if (totals.otherCurrencyCount > 0) {
            Text(
                text = pluralStringResource(R.plurals.money_other_currency, totals.otherCurrencyCount, totals.otherCurrencyCount, currencyCode),
                style = MaterialTheme.typography.bodyMedium,
                color = brand.onInk.copy(alpha = 0.85f),
                modifier = Modifier.padding(horizontal = Dimens.space4),
            )
        }
    }
}

private fun Modifier.statSemantics(label: String, amount: String) =
    padding(horizontal = Dimens.space4).clearAndSetSemantics { contentDescription = "$label $amount" }

@Composable
private fun StatLabel(label: String, modifier: Modifier = Modifier) {
    Text(
        text = label,
        style = MaterialTheme.typography.labelMedium,
        color = LocalBrandColors.current.onInk.copy(alpha = 0.75f),
        modifier = modifier,
    )
}

@Composable
private fun StatAmount(text: String, minor: Long) {
    RollingText(
        text = text,
        rollUp = rememberRollDirection(minor),
        style = statAmountStyle(),
        color = LocalBrandColors.current.onInk,
    )
}

@Composable
private fun statAmountStyle() = MaterialTheme.typography.titleMedium.tabularNumbers()

@Composable
private fun StatDivider() {
    Box(
        Modifier
            .padding(horizontal = Dimens.space4)
            .width(Dimens.hairline)
            .height(32.dp)
            .background(Color.White.copy(alpha = INK_LINE_ALPHA)),
    )
}

/** "₹4,200 more spent than November" / "less" / "the same", or null without last month's spending. */
@Composable
private fun comparison(totals: MoneyTotals, previous: MoneyTotals, month: YearMonth, currencyCode: String): String? {
    if (previous.expenseMinor == 0L) return null
    val last = MoneyText.monthName(month.minusMonths(1))
    val difference = totals.expenseMinor - previous.expenseMinor
    val amount = MoneyText.amount(abs(difference), currencyCode)
    return when {
        difference > 0 -> stringResource(R.string.money_compare_more, amount, last)
        difference < 0 -> stringResource(R.string.money_compare_less, amount, last)
        else -> stringResource(R.string.money_compare_same, last)
    }
}

/** Horizontal bars, longest = the biggest category; tap one for its transactions. */
@Composable
private fun WhereItWent(bars: List<CategoryBar>, currencyCode: String, onOpen: (CategoryBar) -> Unit, modifier: Modifier = Modifier) {
    val max = bars.maxOf { it.totalMinor }.coerceAtLeast(1)
    val otherName = stringResource(R.string.money_category_other_bar)
    val noCategory = stringResource(R.string.money_no_category)
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Dimens.space4)) {
        bars.forEach { bar ->
            val name = when {
                bar.isOther -> otherName
                else -> bar.name ?: noCategory
            }
            AmountBarRow(
                name = name,
                amount = MoneyText.amount(bar.totalMinor, currencyCode),
                fraction = bar.totalMinor.toFloat() / max,
                color = bar.colorHex?.let(CategoryColors::parse) ?: MaterialTheme.colorScheme.outline,
                onClick = { onOpen(bar) },
            ) { MoneyCategoryIcon(if (bar.isOther) "more" else bar.iconKey, bar.colorHex, size = 32.dp) }
        }
    }
}

@ThemePreviews
@Composable
private fun SummaryBandPreview() {
    PreviewSurface {
        Column(Modifier.padding(Dimens.screenPadding)) {
            SummaryBand(
                totals = MoneyTotals(incomeMinor = 8_500_000, expenseMinor = 4_230_000, transactionCount = 20),
                previous = MoneyTotals(expenseMinor = 3_810_000),
                month = YearMonth.of(2026, 12),
                currencyCode = "INR",
            )
            WhereItWent(
                bars = listOf(
                    CategoryBar(1, "Rent", "home", "#00897B", 2_000_000),
                    CategoryBar(2, "Groceries", "cart", "#43A047", 1_200_000),
                    CategoryBar(3, "Food & dining", "restaurant", "#F57C00", 620_000),
                    CategoryBar(null, null, null, null, 410_000, isOther = true),
                ),
                currencyCode = "INR",
                onOpen = {},
                modifier = Modifier.padding(top = Dimens.space16),
            )
        }
    }
}
