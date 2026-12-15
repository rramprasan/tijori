package com.docvault.feature.money.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.docvault.core.datastore.SettingsRepository
import com.docvault.core.util.Money
import com.docvault.feature.documents.domain.DocumentRepository
import com.docvault.feature.money.domain.Commitment
import com.docvault.feature.money.domain.CommitmentFrequency
import com.docvault.feature.money.domain.CommitmentRepository
import com.docvault.feature.money.domain.MoneyCategory
import com.docvault.feature.money.domain.MoneyDues
import com.docvault.feature.money.domain.MoneyKind
import com.docvault.feature.money.domain.MoneyRepository
import com.docvault.feature.money.domain.TransactionKind
import com.docvault.feature.money.work.MoneyDueChecker
import com.docvault.feature.people.domain.Person
import com.docvault.feature.people.domain.PersonRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth
import javax.inject.Inject

/**
 * The bill sheet's fields. [amount] is the typed text.
 * @property stored the bill being edited; null = a new one.
 * @property dueDay follows [firstDue]; 31 = the last day of every month.
 * @property remindDaysBefore null = as in Settings.
 */
data class BillForm(
    val stored: Commitment? = null,
    val title: String = "",
    val amount: String = "",
    val varies: Boolean = false,
    val currencyCode: String = "",
    val frequency: CommitmentFrequency = CommitmentFrequency.MONTHLY,
    val firstDue: LocalDate? = null,
    val dueDay: Int = 1,
    val endDate: LocalDate? = null,
    val autoDebit: Boolean = false,
    val categoryId: Long? = null,
    val accountId: Long? = null,
    val personId: Long? = null,
    val remindDaysBefore: Int? = null,
    val documentId: Long? = null,
    val documentTitle: String? = null,
) {
    val isNew: Boolean get() = stored == null

    /** The first due is the last day of a short month: ask whether that or the day number repeats. */
    val canBeLastDay: Boolean
        get() = firstDue != null && firstDue.dayOfMonth < LAST_DAY && firstDue == YearMonth.from(firstDue).atEndOfMonth()

    fun withFirstDue(date: LocalDate?): BillForm = copy(firstDue = date, dueDay = date?.dayOfMonth ?: dueDay)

    /** The bill as typed, or null without a date or an amount. */
    fun toCommitment(): Commitment? {
        val first = firstDue ?: return null
        val minor = if (varies) null else Money.parseToMinor(amount, currencyCode)?.takeIf { it > 0 } ?: return null
        return (stored ?: Commitment(title = title, amountMinor = minor, currencyCode = currencyCode, anchorDate = first)).copy(
            title = title.trim(),
            amountMinor = minor,
            isVariable = varies,
            frequency = frequency,
            anchorDate = first,
            dueDay = dueDay,
            endDate = endDate,
            autoDebit = autoDebit,
            categoryId = categoryId,
            accountId = accountId,
            personId = personId,
            remindDaysBefore = remindDaysBefore,
            documentId = documentId,
        )
    }

    companion object {
        const val LAST_DAY = 31
    }
}

/** What is wrong with the form, in the order of its fields. */
enum class BillError { NAME, AMOUNT, DATE, END }

/**
 * The dates the form leads to, to check it before saving.
 * @property next the dues after the first one; from today on once that one has passed.
 * @property pastCount dues before today that saving adds: recorded as paid ([pastIsRecorded]) or overdue.
 */
data class BillSchedule(
    val next: List<LocalDate> = emptyList(),
    val pastCount: Int = 0,
    val pastIsRecorded: Boolean = false,
)

data class BillEditorUiState(
    val open: Boolean = false,
    val form: BillForm = BillForm(),
    val errors: Set<BillError> = emptySet(),
    val schedule: BillSchedule = BillSchedule(),
    val categories: List<MoneyCategory> = emptyList(),
    val paidWith: List<PaidWithOption> = emptyList(),
    val people: List<Person> = emptyList(),
    /** "Remind me before a bill is due" in Settings. */
    val defaultRemindDays: Int = Commitment.REMIND_DAYS_BEFORE,
    val today: LocalDate = LocalDate.now(),
    val saving: Boolean = false,
    val accountDraft: AccountDraft? = null,
)

sealed interface BillEditorEvent {
    data object Saved : BillEditorEvent

    /** Save was tapped and [errors] say what is missing. */
    data class Invalid(val errors: Set<BillError>) : BillEditorEvent
}

/**
 * Adds or edits a bill (section 17 part B) in a sheet. Hosted by Bills & subscriptions, the Money
 * tab and a document's page ("Track premium"); each host has its own instance and calls [add] or [edit].
 */
@HiltViewModel
class BillEditorViewModel @Inject constructor(
    private val commitmentRepository: CommitmentRepository,
    private val moneyRepository: MoneyRepository,
    private val settingsRepository: SettingsRepository,
    private val documentRepository: DocumentRepository,
    private val dueChecker: MoneyDueChecker,
    private val paidWith: PaidWithChoices,
    personRepository: PersonRepository,
) : ViewModel() {

    private data class SheetState(
        val open: Boolean = false,
        val form: BillForm = BillForm(),
        val errors: Set<BillError> = emptySet(),
        val today: LocalDate = LocalDate.now(),
        val saving: Boolean = false,
        val accountDraft: AccountDraft? = null,
    )

    private val sheet = FormState(SheetState())

    val uiState: StateFlow<BillEditorUiState> = combine(
        sheet.flow,
        moneyRepository.observeCategories(),
        paidWith.choices,
        personRepository.observeAll(),
        settingsRepository.settings.map { it.moneyDueDaysBefore },
    ) { state, categories, choices, people, remindDays ->
        BillEditorUiState(
            open = state.open,
            form = state.form,
            errors = state.errors,
            schedule = schedule(state.form, state.today),
            categories = categories.filter { it.kind == MoneyKind.EXPENSE },
            paidWith = choices.options(setOfNotNull(state.form.accountId)),
            people = people,
            defaultRemindDays = remindDays,
            today = state.today,
            saving = state.saving,
            accountDraft = state.accountDraft,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), BillEditorUiState())

    /** [state] with the fields as typed right now (see [FormState]). Call it in composition. */
    fun typed(state: BillEditorUiState): BillEditorUiState = sheet.value.let { state.copy(form = it.form, accountDraft = it.accountDraft) }

    private val _events = Channel<BillEditorEvent>(Channel.BUFFERED)
    val events: Flow<BillEditorEvent> = _events.receiveAsFlow()

    /** Adds a bill; [prefill] is what a document already knows about it ("Track premium"). */
    fun add(prefill: BillForm = BillForm()) {
        viewModelScope.launch {
            val form = prefill.copy(
                currencyCode = settingsRepository.defaultCurrencyCode(),
                accountId = prefill.accountId ?: moneyRepository.lastUsedAccountId(TransactionKind.EXPENSE) ?: paidWith.firstPickable(),
            )
            sheet.value = SheetState(open = true, form = form)
        }
    }

    fun edit(commitmentId: Long) {
        viewModelScope.launch {
            val bill = commitmentRepository.getCommitment(commitmentId) ?: return@launch
            val form = BillForm(
                stored = bill,
                title = bill.title,
                amount = bill.fixedAmountMinor?.let { Money.toInput(it, bill.currencyCode) }.orEmpty(),
                varies = bill.isVariable,
                currencyCode = bill.currencyCode,
                frequency = bill.frequency,
                firstDue = bill.anchorDate,
                dueDay = bill.dueDay,
                endDate = bill.endDate,
                autoDebit = bill.autoDebit,
                categoryId = bill.categoryId,
                accountId = bill.accountId,
                personId = bill.personId,
                remindDaysBefore = bill.remindDaysBefore,
                documentId = bill.documentId,
                documentTitle = bill.documentId?.let { documentRepository.getById(it) }?.title,
            )
            sheet.value = SheetState(open = true, form = form)
        }
    }

    /** The sheet is gone (swiped away, Cancel, or after saving). */
    fun close() {
        sheet.value = SheetState()
    }

    fun updateForm(transform: (BillForm) -> BillForm) {
        sheet.update { it.copy(form = transform(it.form), errors = emptySet()) }
    }

    fun pickAccount(option: PaidWithOption) {
        viewModelScope.launch {
            val id = paidWith.accountId(option) ?: return@launch
            updateForm { it.copy(accountId = id) }
        }
    }

    fun startAddAccount() = sheet.update { it.copy(accountDraft = AccountDraft()) }

    fun updateAccountDraft(transform: (AccountDraft) -> AccountDraft) =
        sheet.update { state -> state.copy(accountDraft = state.accountDraft?.let(transform)?.copy(error = null)) }

    fun dismissAccountDraft() = sheet.update { it.copy(accountDraft = null) }

    fun saveAccountDraft() {
        val draft = sheet.value.accountDraft ?: return
        viewModelScope.launch {
            val error = paidWith.add(draft) { id ->
                sheet.update { it.copy(accountDraft = null, form = it.form.copy(accountId = id)) }
            }
            if (error != null) sheet.update { it.copy(accountDraft = draft.copy(error = error)) }
        }
    }

    fun save() {
        val state = sheet.value
        if (state.saving || !state.open) return
        val form = state.form
        val bill = form.toCommitment()
        val errors = buildSet {
            if (form.title.isBlank()) add(BillError.NAME)
            if (!form.varies && (Money.parseToMinor(form.amount, form.currencyCode) ?: 0) <= 0) add(BillError.AMOUNT)
            if (form.firstDue == null) add(BillError.DATE)
            if (form.endDate != null && form.firstDue != null && form.endDate < form.firstDue) add(BillError.END)
        }
        if (errors.isNotEmpty() || bill == null) {
            sheet.update { it.copy(errors = errors) }
            _events.trySend(BillEditorEvent.Invalid(errors))
            return
        }
        sheet.update { it.copy(saving = true) }
        viewModelScope.launch {
            try {
                commitmentRepository.saveCommitment(bill)
                // An auto-debit that is due already is recorded now, not at tomorrow's check (D174).
                dueChecker.refresh()
                _events.send(BillEditorEvent.Saved)
            } finally {
                // Saved closes the sheet, so a second tap on Save must find it closing, not saving again.
                sheet.update { it.copy(saving = it.form == form) }
            }
        }
    }

    private fun schedule(form: BillForm, today: LocalDate): BillSchedule {
        val first = form.firstDue ?: return BillSchedule()
        // Only the dates matter here, so a missing amount doesn't.
        val bill = form.copy(varies = true).toCommitment() ?: return BillSchedule()
        val from = if (first < today) today else first.plusDays(1)
        val next = MoneyDues.datesIn(bill, from, from.plusMonths(form.frequency.months * (NEXT_DATES + 1L))).take(NEXT_DATES)
        val stored = form.stored
        // A stored auto-debit only records from where it left off (D169).
        val recorded = form.autoDebit && !form.varies &&
            (stored == null || (stored.recordsItself && stored.autoRecordedThrough == null))
        val past = when {
            first >= today -> emptyList()
            stored == null -> MoneyDues.datesIn(bill, first, today.minusDays(1))
            // Editing only adds dues when the first one moves back; a paused bill has none.
            !stored.isActive || first >= stored.anchorDate -> emptyList()
            else -> MoneyDues.datesIn(bill, first, minOf(today, stored.anchorDate).minusDays(1))
        }
        return BillSchedule(next, past.size, recorded)
    }

    private companion object {
        const val NEXT_DATES = 2
    }
}
