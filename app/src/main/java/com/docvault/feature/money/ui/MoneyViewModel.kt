package com.docvault.feature.money.ui

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.docvault.core.datastore.SettingsRepository
import com.docvault.core.util.Money
import com.docvault.feature.categories.domain.CategoryRepository
import com.docvault.feature.money.domain.AllDues
import com.docvault.feature.money.domain.BillTotal
import com.docvault.feature.money.domain.BudgetProgress
import com.docvault.feature.money.domain.BudgetRepository
import com.docvault.feature.money.domain.Budgets
import com.docvault.feature.money.domain.CardBillRepository
import com.docvault.feature.money.domain.CategoryTotal
import com.docvault.feature.money.domain.CommitmentRepository
import com.docvault.feature.money.domain.Debt
import com.docvault.feature.money.domain.DebtRepository
import com.docvault.feature.money.domain.DebtTotals
import com.docvault.feature.money.domain.Debts
import com.docvault.feature.money.domain.DueGroup
import com.docvault.feature.money.domain.DueStatus
import com.docvault.feature.money.domain.LoanInstallment
import com.docvault.feature.money.domain.LoanProgress
import com.docvault.feature.money.domain.LoanRecord
import com.docvault.feature.money.domain.LoanRepository
import com.docvault.feature.money.domain.MoneyDue
import com.docvault.feature.money.domain.MoneyDues
import com.docvault.feature.money.domain.MoneyRepository
import com.docvault.feature.money.domain.MoneyTotals
import com.docvault.feature.money.domain.MoneyTransaction
import com.docvault.feature.money.domain.TransactionFilter
import com.docvault.feature.money.work.MoneyDueChecker
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth
import javax.inject.Inject

/** One bar of "Where it went": a category, or [isOther] = everything after the top five. */
data class CategoryBar(
    val categoryId: Long?,
    val name: String?,
    val iconKey: String?,
    val colorHex: String?,
    val totalMinor: Long,
    val isOther: Boolean = false,
)

data class MoneyUiState(
    val isLoading: Boolean = true,
    /** Settings → Money → "Track money" (D138). */
    val enabled: Boolean = true,
    val month: YearMonth = YearMonth.now(),
    val today: LocalDate = LocalDate.now(),
    /** The Settings currency: Money uses one (D143). */
    val currencyCode: String = "",
    val totals: MoneyTotals = MoneyTotals(),
    val previousTotals: MoneyTotals = MoneyTotals(),
    val whereItWent: List<CategoryBar> = emptyList(),
    /** This month's transactions, newest first (the screen shows the first few). */
    val transactions: List<MoneyTransaction> = emptyList(),
    /** The Due list; it doesn't follow [month] (D172). */
    val dues: Map<DueGroup, List<MoneyDue>> = emptyMap(),
    /** With no [dues]: what comes after them. */
    val nextDue: MoneyDue? = null,
    val hasBills: Boolean = false,
    /** Loans that still run, or have an EMI waiting to be paid (part C). */
    val loans: List<LoanSummary> = emptyList(),
    /** What their EMIs add up to in a month, in [currencyCode]. */
    val emiTotal: BillTotal = BillTotal(),
    /** Where "Add a loan" puts it. */
    val loansCategoryId: Long? = null,
    /** The budgets in [currencyCode] with what was spent; only for the current month (D228). */
    val budgets: List<BudgetProgress> = emptyList(),
    /** Any budget at all, in any currency: without one, a tile offers them. */
    val hasBudgets: Boolean = true,
    /** What the open debts add up to in [currencyCode] (part D); it doesn't follow [month] (D236). */
    val debtTotals: DebtTotals = DebtTotals(),
    /** Open debts whose remind day has come, the earliest first. */
    val dueDebts: List<Debt> = emptyList(),
    /** Any open debt, in any currency: without one, a tile offers lend & borrow. */
    val hasOpenDebts: Boolean = true,
) {
    val canGoForward: Boolean get() = month < YearMonth.from(today)
}

/** A loan as a row: where it stands on a day. */
data class LoanSummary(
    val record: LoanRecord,
    val progress: LoanProgress,
    val overdue: Int = 0,
    /** See [MoneyDues.shownInstallments]. */
    val installments: List<LoanInstallment> = record.plan.installments,
)

sealed interface MoneyEvent {
    /** "Skip this time" was tapped: offer Undo. */
    data class DueSkipped(val due: MoneyDue) : MoneyEvent
}

/** The Money tab (section 17): what is due, a month's summary, where it went and what was recorded. */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class MoneyViewModel @Inject constructor(
    private val savedStateHandle: SavedStateHandle,
    private val moneyRepository: MoneyRepository,
    private val settingsRepository: SettingsRepository,
    private val commitmentRepository: CommitmentRepository,
    private val cardBillRepository: CardBillRepository,
    private val dueChecker: MoneyDueChecker,
    allDues: AllDues,
    loanRepository: LoanRepository,
    categoryRepository: CategoryRepository,
    budgetRepository: BudgetRepository,
    debtRepository: DebtRepository,
) : ViewModel() {

    private val month: StateFlow<YearMonth> = savedStateHandle.getStateFlow(KEY_MONTH, YearMonth.now().toString())
        .map(YearMonth::parse)
        .stateIn(viewModelScope, SharingStarted.Eagerly, YearMonth.now())

    private data class MonthData(
        val month: YearMonth,
        val currencyCode: String,
        val totals: MoneyTotals,
        val previous: MoneyTotals,
        val categories: List<CategoryTotal>,
        val transactions: List<MoneyTransaction>,
    )

    /** Money's currency: the Settings one, else the phone's (D143). */
    private val currency = settingsRepository.settings.map { it.defaultCurrency ?: Money.deviceCurrencyCode() }.distinctUntilChanged()

    private val monthData = combine(month, currency, ::Pair).flatMapLatest { (month, currency) ->
        combine(
            moneyRepository.observeTotals(month, currency),
            moneyRepository.observeTotals(month.minusMonths(1), currency),
            moneyRepository.observeCategoryTotals(month, currency),
            moneyRepository.observeTransactions(TransactionFilter.forMonth(month)),
        ) { totals, previous, categories, transactions ->
            MonthData(month, currency, totals, previous, categories, transactions)
        }
    }

    private data class Bills(
        val today: LocalDate,
        val dues: List<MoneyDue>,
        val hasBills: Boolean,
        val loans: List<LoanRecord>,
        val loansCategoryId: Long?,
    )

    private val today = MutableStateFlow(LocalDate.now())

    private val bills = today.flatMapLatest { today ->
        combine(
            allDues.observe(today),
            commitmentRepository.observeCommitments(),
            loanRepository.observeLoans(),
            categoryRepository.observeAll(),
        ) { dues, all, loans, categories ->
            Bills(today, dues, all.isNotEmpty(), loans, categories.firstOrNull { it.isLoans }?.id)
        }
    }

    private val _events = Channel<MoneyEvent>(Channel.BUFFERED)
    val events: Flow<MoneyEvent> = _events.receiveAsFlow()

    val uiState: StateFlow<MoneyUiState> = combine(
        monthData,
        settingsRepository.settings,
        bills,
        budgetRepository.observeBudgets(),
        debtRepository.observeDebts(),
    ) { data, settings, bills, budgets, debts ->
        val dues = MoneyDues.dueList(bills.dues, bills.today, settings.moneyDueDaysBefore)
        MoneyUiState(
            isLoading = false,
            enabled = settings.moneyEnabled,
            month = data.month,
            today = bills.today,
            currencyCode = data.currencyCode,
            totals = data.totals,
            previousTotals = data.previous,
            whereItWent = bars(data.categories),
            transactions = data.transactions,
            dues = dues,
            nextDue = if (dues.isEmpty()) bills.dues.firstOrNull { it.isPending && it.dueDate >= bills.today } else null,
            hasBills = bills.hasBills,
            loans = bills.loans.map { summaryOf(it, bills.dues, bills.today) }.filter { it.overdue > 0 || !it.record.isOver(bills.today) },
            emiTotal = emiTotal(bills.loans, data.currencyCode, bills.today),
            loansCategoryId = bills.loansCategoryId,
            // A limit has no history, so earlier months show none (D228).
            budgets = if (data.month == YearMonth.from(bills.today)) Budgets.progress(budgets, data.categories, data.currencyCode) else emptyList(),
            hasBudgets = budgets.isNotEmpty(),
            debtTotals = Debts.totals(debts, data.currencyCode),
            dueDebts = Debts.due(debts, bills.today),
            hasOpenDebts = debts.any { !it.isSettled },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MoneyUiState())

    fun showMonth(month: YearMonth) {
        if (month > YearMonth.now()) return
        savedStateHandle[KEY_MONTH] = month.toString()
    }

    fun previousMonth() = showMonth(month.value.minusMonths(1))

    fun nextMonth() = showMonth(month.value.plusMonths(1))

    /** Turns Money back on from the tab (if it was turned off while the tab was still open). */
    fun turnOn() {
        viewModelScope.launch {
            settingsRepository.setMoneyEnabled(true)
            dueChecker.refresh()
        }
    }

    /** The tab is shown (again): the day may have changed and auto-debits may be due (D174). */
    fun refresh() {
        today.value = LocalDate.now()
        viewModelScope.launch { dueChecker.refresh() }
    }

    /** "Skip this time", or "Nothing to pay" for a new card statement. */
    fun skip(due: MoneyDue) {
        viewModelScope.launch {
            val bill = due.cardBill
            if (bill != null) {
                cardBillRepository.settle(bill.card.documentId, bill.statementDate, bill.dueDate)
            } else {
                commitmentRepository.skipDue(due.commitment.id, due.dueDate)
            }
            dueChecker.refresh()
            _events.send(MoneyEvent.DueSkipped(due))
        }
    }

    fun undoSkip(due: MoneyDue) {
        viewModelScope.launch {
            val bill = due.cardBill
            if (bill != null) {
                cardBillRepository.reopen(bill.card.documentId, bill.statementDate)
            } else {
                commitmentRepository.unskipDue(due.commitment.id, due.dueDate)
            }
            dueChecker.refresh()
        }
    }

    private companion object {
        const val KEY_MONTH = "money_month"
        const val TOP_CATEGORIES = 5

        fun emiTotal(loans: List<LoanRecord>, currencyCode: String, today: LocalDate): BillTotal {
            val emis = loans.mapNotNull { record -> record.emiFrom(today)?.let { record.loan.currencyCode to it } }
            val known = emis.filter { it.first == currencyCode }
            return BillTotal(known.sumOf { it.second }, emis.size, emis.size - known.size)
        }

        /** The top five categories, then one "Other" bar for the rest. */
        fun bars(totals: List<CategoryTotal>): List<CategoryBar> {
            val positive = totals.filter { it.totalMinor > 0 }
            val top = positive.take(TOP_CATEGORIES).map { CategoryBar(it.categoryId, it.name, it.iconKey, it.colorHex, it.totalMinor) }
            val rest = positive.drop(TOP_CATEGORIES)
            return if (rest.isEmpty()) {
                top
            } else {
                top + CategoryBar(null, null, null, null, rest.sumOf { it.totalMinor }, isOther = true)
            }
        }
    }
}

/**
 * Where [record] stands on [today]. EMIs count as paid from their date on, but for one due today
 * that still waits for "Mark paid"; those overdue are only counted ([LoanSummary.overdue]).
 */
internal fun summaryOf(record: LoanRecord, dues: List<MoneyDue>, today: LocalDate): LoanSummary {
    val own = dues.filter { it.loanDocumentId == record.loan.documentId }
    val waitsToday = own.any { it.dueDate == today && it.isOpen }
    val installments = MoneyDues.shownInstallments(record, own)
    val progress = record.plan.progressOn(if (waitsToday) today.minusDays(1) else today)
    return LoanSummary(
        record = record,
        progress = if (record.isOver(today) && record.loan.closedOn != null) {
            progress.copy(emisPaid = installments.size, emisLeft = 0, interestPaidMinor = installments.sumOf { it.interestMinor }, interestLeftMinor = 0)
        } else {
            progress
        },
        overdue = own.count { it.status == DueStatus.OVERDUE },
        installments = installments,
    )
}
