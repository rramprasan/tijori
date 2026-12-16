package com.docvault.feature.money.ui

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.docvault.core.datastore.SettingsRepository
import com.docvault.core.util.Money
import com.docvault.feature.money.domain.DueStatus
import com.docvault.feature.money.domain.LoanComparison
import com.docvault.feature.money.domain.LoanEvent
import com.docvault.feature.money.domain.LoanEventKind
import com.docvault.feature.money.domain.LoanInput
import com.docvault.feature.money.domain.LoanRecord
import com.docvault.feature.money.domain.LoanRepository
import com.docvault.feature.money.domain.MoneyDue
import com.docvault.feature.money.domain.MoneyRepository
import com.docvault.feature.money.domain.MoneyTransaction
import com.docvault.feature.money.domain.PrepayMode
import com.docvault.feature.money.domain.TransactionKind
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
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

/**
 * @property loan the document's loan; null when it has none, and while Money is off.
 * @property nextOpen the EMI "Mark paid" is for: the oldest one that is due and not paid.
 * @property unpaidDates the EMIs up to today that aren't paid yet; the schedule doesn't tick them.
 * @property recordedDates the EMIs that have an entry here.
 * @property cardLoans the loans whose EMIs are charged to this card, when the document is one.
 */
data class LoanUiState(
    val isLoading: Boolean = true,
    val moneyEnabled: Boolean = false,
    val today: LocalDate = LocalDate.now(),
    val loan: LoanSummary? = null,
    val nextOpen: MoneyDue? = null,
    val unpaidDates: Set<LocalDate> = emptySet(),
    val recordedDates: List<LocalDate> = emptyList(),
    val cardLoans: List<LoanSummary> = emptyList(),
)

enum class LoanAction { PREPAY, RATE, CLOSE }

/** What is wrong in the loan sheet. */
enum class LoanSheetError { AMOUNT, AMOUNT_TOO_HIGH, RATE, DATE, EMI, EMI_TOO_LOW }

/**
 * Prepay, Rate changed or Close loan. Text stays as typed.
 * @property amount the prepayment, or what closing cost.
 * @property amountTyped false while closing suggests the remaining principal.
 * @property bankEmi the EMI the bank named, with [PrepayMode.REDUCE_EMI]; "" = worked out.
 * @property paidOff closing: a last payment was made, else it just ended.
 */
data class LoanSheet(
    val action: LoanAction,
    val amount: String = "",
    val amountTyped: Boolean = false,
    val rate: String = "",
    val date: LocalDate? = LocalDate.now(),
    val mode: PrepayMode = PrepayMode.REDUCE_TENURE,
    val bankEmi: String = "",
    val paidOff: Boolean = true,
    val accountId: Long? = null,
    val errors: Set<LoanSheetError> = emptySet(),
    val saving: Boolean = false,
    val accountDraft: AccountDraft? = null,
) {
    /** The event as typed with [mode], or null without a date or an amount / rate. */
    fun toEvent(record: LoanRecord, mode: PrepayMode = this.mode, withBankEmi: Boolean = true): LoanEvent? {
        val day = date ?: return null
        val currency = record.loan.currencyCode
        val emi = if (withBankEmi && mode == PrepayMode.REDUCE_EMI && bankEmi.isNotBlank()) Money.parseToMinor(bankEmi, currency) else null
        val event = LoanEvent(
            loanDocumentId = record.loan.documentId,
            date = day,
            kind = if (action == LoanAction.RATE) LoanEventKind.RATE_CHANGE else LoanEventKind.PREPAYMENT,
            mode = mode,
            newEmiMinor = emi?.takeIf { it > 0 },
        )
        return if (action == LoanAction.RATE) {
            event.copy(newRateBps = LoanInput.parseRate(rate) ?: return null)
        } else {
            event.copy(amountMinor = amountMinor(currency) ?: return null)
        }
    }

    fun amountMinor(currencyCode: String): Long? = Money.parseToMinor(amount, currencyCode)?.takeIf { it > 0 }
}

/** Taking back a prepayment or rate change, or reopening the loan ([event] null). [entry] goes with it. */
data class LoanUndo(val event: LoanEvent?, val entry: MoneyTransaction?)

/**
 * A document's loan (section 17 part C): what its page and the schedule show, and the Prepay, Rate
 * changed and Close loan sheets. Both screens' routes have a `documentId`.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class LoanViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val loanRepository: LoanRepository,
    private val moneyRepository: MoneyRepository,
    private val paidWith: PaidWithChoices,
    private val dueChecker: MoneyDueChecker,
    settingsRepository: SettingsRepository,
) : ViewModel() {

    private val documentId: Long = requireNotNull(savedStateHandle["documentId"])
    private val today = MutableStateFlow(LocalDate.now())

    val uiState: StateFlow<LoanUiState> =
        combine(settingsRepository.settings.map { it.moneyEnabled }.distinctUntilChanged(), today, ::Pair)
            .flatMapLatest { (enabled, today) ->
                if (!enabled) return@flatMapLatest flowOf(LoanUiState(isLoading = false, today = today))
                combine(loanRepository.observeLoans(), loanRepository.observeDues(today)) { loans, dues -> stateOf(loans, dues, today) }
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LoanUiState())

    private fun stateOf(loans: List<LoanRecord>, dues: List<MoneyDue>, today: LocalDate): LoanUiState {
        val own = dues.filter { it.loanDocumentId == documentId }
        val open = own.filter { it.isOpen && it.dueDate <= today }
        return LoanUiState(
            isLoading = false,
            moneyEnabled = true,
            today = today,
            loan = loans.firstOrNull { it.loan.documentId == documentId }?.let { summaryOf(it, own, today) },
            nextOpen = open.firstOrNull(),
            unpaidDates = open.mapTo(HashSet()) { it.dueDate },
            recordedDates = own.filter { it.status == DueStatus.PAID }.map { it.dueDate },
            cardLoans = loans.filter { it.cardDocumentId == documentId && !it.isOver(today) }.map { summaryOf(it, dues, today) },
        )
    }

    /** The page is shown again, maybe on another day. */
    fun refresh() {
        today.value = LocalDate.now()
    }

    // --- The sheet ---

    private val sheetState = FormState<LoanSheet?>(null)

    /** Null = closed. Compose state (see [FormState]): read it in composition. */
    val sheet: LoanSheet? get() = sheetState.value

    /** Null until they are loaded: a chip row that starts without them would open at its end. */
    val paidWithOptions: StateFlow<List<PaidWithOption>?> =
        combine(sheetState.flow.map { it?.accountId }.distinctUntilChanged(), paidWith.choices) { chosen, choices ->
            choices.options(setOfNotNull(chosen))
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _saved = Channel<LoanAction>(Channel.BUFFERED)

    /** Something was saved: the sheet can close. */
    val saved: Flow<LoanAction> = _saved.receiveAsFlow()

    fun open(action: LoanAction) {
        val record = uiState.value.loan?.record ?: return
        viewModelScope.launch {
            val account = record.loan.accountId ?: moneyRepository.lastUsedAccountId(TransactionKind.EXPENSE) ?: paidWith.firstPickable()
            val sheet = LoanSheet(action = action, date = LocalDate.now(), accountId = account)
            sheetState.value = if (action == LoanAction.CLOSE) sheet.withRemaining(record) else sheet
        }
    }

    fun close() {
        sheetState.value = null
    }

    fun update(transform: (LoanSheet) -> LoanSheet) {
        val record = uiState.value.loan?.record
        sheetState.update { current ->
            val changed = current?.let(transform)?.copy(errors = emptySet())
            if (changed?.action == LoanAction.CLOSE && !changed.amountTyped && record != null) changed.withRemaining(record) else changed
        }
    }

    /** Closing costs what is still owed that day, unless another amount was typed. */
    private fun LoanSheet.withRemaining(record: LoanRecord): LoanSheet {
        val owed = date?.let { record.plan.owedOn(it) } ?: 0
        return copy(amount = if (owed > 0) Money.toInput(owed, record.loan.currencyCode) else "")
    }

    fun pickAccount(option: PaidWithOption) {
        viewModelScope.launch {
            val id = paidWith.accountId(option) ?: return@launch
            update { it.copy(accountId = id) }
        }
    }

    fun startAddAccount() = update { it.copy(accountDraft = AccountDraft()) }

    fun updateAccountDraft(transform: (AccountDraft) -> AccountDraft) =
        update { state -> state.copy(accountDraft = state.accountDraft?.let(transform)?.copy(error = null)) }

    fun dismissAccountDraft() = update { it.copy(accountDraft = null) }

    fun saveAccountDraft() {
        val draft = sheet?.accountDraft ?: return
        viewModelScope.launch {
            val error = paidWith.add(draft) { id -> update { it.copy(accountDraft = null, accountId = id) } }
            if (error != null) update { it.copy(accountDraft = draft.copy(error = error)) }
        }
    }

    fun save() {
        val sheet = sheet ?: return
        val record = uiState.value.loan?.record ?: return
        if (sheet.saving) return
        val errors = errorsOf(sheet, record)
        if (errors.isNotEmpty()) {
            sheetState.value = sheet.copy(errors = errors)
            return
        }
        sheetState.value = sheet.copy(saving = true)
        viewModelScope.launch {
            try {
                when (sheet.action) {
                    LoanAction.PREPAY -> {
                        val event = requireNotNull(sheet.toEvent(record))
                        val amount = requireNotNull(event.amountMinor)
                        loanRepository.prepay(event, entry(record, sheet, event.date, amount, principalMinor = amount))
                    }
                    LoanAction.RATE -> loanRepository.addEvent(requireNotNull(sheet.toEvent(record)))
                    LoanAction.CLOSE -> {
                        val day = requireNotNull(sheet.date)
                        val amount = if (sheet.paidOff) sheet.amountMinor(record.loan.currencyCode) else null
                        // What was paid on top of the principal is interest and charges.
                        val payment = amount?.let { entry(record, sheet, day, it, principalMinor = minOf(it, record.plan.owedOn(day))) }
                        loanRepository.close(documentId, day, payment)
                    }
                }
                dueChecker.refresh()
                _saved.send(sheet.action)
            } finally {
                sheetState.update { it?.copy(saving = false) }
            }
        }
    }

    private fun entry(record: LoanRecord, sheet: LoanSheet, date: LocalDate, amountMinor: Long, principalMinor: Long) = MoneyTransaction(
        kind = TransactionKind.EXPENSE,
        amountMinor = amountMinor,
        currencyCode = record.loan.currencyCode,
        date = date,
        categoryId = record.categoryId,
        accountId = sheet.accountId,
        personId = record.personId,
        documentId = documentId,
        note = record.title,
        principalMinor = principalMinor,
        interestMinor = amountMinor - principalMinor,
    )

    private fun errorsOf(sheet: LoanSheet, record: LoanRecord): Set<LoanSheetError> = buildSet {
        val currency = record.loan.currencyCode
        val day = sheet.date
        if (day == null) add(LoanSheetError.DATE)
        when (sheet.action) {
            LoanAction.PREPAY -> {
                val amount = sheet.amountMinor(currency)
                if (amount == null) {
                    add(LoanSheetError.AMOUNT)
                } else if (day != null && amount >= record.plan.owedOn(day)) {
                    add(LoanSheetError.AMOUNT_TOO_HIGH)
                }
            }
            LoanAction.RATE -> if (LoanInput.parseRate(sheet.rate) == null) add(LoanSheetError.RATE)
            LoanAction.CLOSE -> if (sheet.paidOff && sheet.amountMinor(currency) == null) add(LoanSheetError.AMOUNT)
        }
        if (sheet.action == LoanAction.CLOSE) return@buildSet
        if (sheet.mode == PrepayMode.REDUCE_EMI && sheet.bankEmi.isNotBlank() && (Money.parseToMinor(sheet.bankEmi, currency) ?: 0) <= 0) {
            add(LoanSheetError.EMI)
        }
        if (isEmpty()) {
            val event = sheet.toEvent(record)
            if (event == null || LoanComparison.of(record, event) == null) add(LoanSheetError.EMI_TOO_LOW)
        }
    }

    // --- Taking things back ---

    private val _undo = MutableStateFlow<LoanUndo?>(null)
    val undo: StateFlow<LoanUndo?> = _undo

    fun requestUndo(event: LoanEvent) {
        viewModelScope.launch { _undo.value = LoanUndo(event, loanRepository.prepaymentEntry(event)) }
    }

    fun requestReopen() {
        viewModelScope.launch { _undo.value = LoanUndo(null, loanRepository.closingEntry(documentId)) }
    }

    fun dismissUndo() {
        _undo.value = null
    }

    fun confirmUndo() {
        val undo = _undo.value ?: return
        _undo.value = null
        viewModelScope.launch {
            val event = undo.event
            if (event != null) {
                loanRepository.undoEvent(event, withEntry = undo.entry != null)
            } else {
                loanRepository.reopen(documentId, withEntry = undo.entry != null)
            }
            dueChecker.refresh()
        }
    }
}
