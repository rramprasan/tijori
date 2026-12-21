package com.docvault.feature.money.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.docvault.core.datastore.SettingsRepository
import com.docvault.core.util.Money
import com.docvault.feature.money.domain.Debt
import com.docvault.feature.money.domain.DebtDirection
import com.docvault.feature.money.domain.DebtRepository
import com.docvault.feature.money.domain.Debts
import com.docvault.feature.money.work.DebtChecker
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.util.Locale
import javax.inject.Inject

/**
 * The lend & borrow sheet's fields. [amount] and [repaid] are the typed text.
 * @property stored the debt being edited; null = a new one.
 */
data class DebtForm(
    val stored: Debt? = null,
    val direction: DebtDirection = DebtDirection.LENT,
    val name: String = "",
    val amount: String = "",
    val repaid: String = "",
    val currencyCode: String = "",
    val date: LocalDate = LocalDate.now(),
    val remindOn: LocalDate? = null,
    val note: String = "",
) {
    val isNew: Boolean get() = stored == null

    /** The debt as typed, or null without a name or an amount, or with too much repaid. */
    fun toDebt(): Debt? {
        val amountMinor = Money.parseToMinor(amount, currencyCode)?.takeIf { it > 0 } ?: return null
        val repaidMinor = repaidMinor() ?: return null
        if (name.isBlank() || repaidMinor > amountMinor) return null
        return (stored ?: Debt(direction = direction, name = name, amountMinor = amountMinor, currencyCode = currencyCode, date = date)).copy(
            direction = direction,
            name = name.trim(),
            amountMinor = amountMinor,
            repaidMinor = repaidMinor,
            date = date,
            remindOn = remindOn,
            note = note.trim().ifEmpty { null },
        )
    }

    /** Empty = 0; null when it isn't an amount. */
    fun repaidMinor(): Long? = if (repaid.isBlank()) 0 else Money.parseToMinor(repaid, currencyCode)?.takeIf { it >= 0 }
}

/** What is wrong with the form, in the order of its fields. */
enum class DebtError { NAME, AMOUNT, REPAID }

data class DebtEditorUiState(
    val open: Boolean = false,
    val form: DebtForm = DebtForm(),
    val errors: Set<DebtError> = emptySet(),
    /** Names used before that start with what is typed, the latest first: one tap fills the name. */
    val names: List<String> = emptyList(),
    val saving: Boolean = false,
)

sealed interface DebtEditorEvent {
    data object Saved : DebtEditorEvent

    /** Save was tapped and [errors] say what is missing. */
    data class Invalid(val errors: Set<DebtError>) : DebtEditorEvent
}

/** Adds or edits money lent or borrowed (section 17 part D) in a sheet. Hosts call [add] or [edit]. */
@HiltViewModel
class DebtEditorViewModel @Inject constructor(
    private val debtRepository: DebtRepository,
    private val settingsRepository: SettingsRepository,
    private val debtChecker: DebtChecker,
) : ViewModel() {

    private data class SheetState(
        val open: Boolean = false,
        val form: DebtForm = DebtForm(),
        val errors: Set<DebtError> = emptySet(),
        val saving: Boolean = false,
    )

    private val sheet = FormState(SheetState())

    val uiState: StateFlow<DebtEditorUiState> = combine(sheet.flow, debtRepository.observeDebts()) { state, debts ->
        val typed = state.form.name.trim()
        DebtEditorUiState(
            open = state.open,
            form = state.form,
            errors = state.errors,
            // The debts come newest first, so the first of each name is its latest use.
            names = debts.asSequence()
                .map { it.name }
                .distinctBy { it.lowercase(Locale.getDefault()) }
                .filter { it.startsWith(typed, ignoreCase = true) && !it.equals(typed, ignoreCase = true) }
                .take(MAX_NAMES)
                .toList(),
            saving = state.saving,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DebtEditorUiState())

    /** [state] with the fields as typed right now (see [FormState]). Call it in composition. */
    fun typed(state: DebtEditorUiState): DebtEditorUiState = state.copy(form = sheet.value.form)

    private val _events = Channel<DebtEditorEvent>(Channel.BUFFERED)
    val events: Flow<DebtEditorEvent> = _events.receiveAsFlow()

    fun add() {
        viewModelScope.launch {
            sheet.value = SheetState(open = true, form = DebtForm(currencyCode = settingsRepository.defaultCurrencyCode()))
        }
    }

    fun edit(debtId: Long) {
        viewModelScope.launch {
            val debt = debtRepository.getDebt(debtId) ?: return@launch
            val form = DebtForm(
                stored = debt,
                direction = debt.direction,
                name = debt.name,
                amount = Money.toInput(debt.amountMinor, debt.currencyCode),
                repaid = if (debt.repaidMinor > 0) Money.toInput(debt.repaidMinor, debt.currencyCode) else "",
                currencyCode = debt.currencyCode,
                date = debt.date,
                remindOn = debt.remindOn,
                note = debt.note.orEmpty(),
            )
            sheet.value = SheetState(open = true, form = form)
        }
    }

    /** The sheet is gone (swiped away, Cancel, or after saving). */
    fun close() {
        sheet.value = SheetState()
    }

    fun updateForm(transform: (DebtForm) -> DebtForm) {
        sheet.update { it.copy(form = transform(it.form), errors = emptySet()) }
    }

    fun save() {
        val state = sheet.value
        if (state.saving || !state.open) return
        val form = state.form
        val amount = Money.parseToMinor(form.amount, form.currencyCode)?.takeIf { it > 0 }
        val repaid = form.repaidMinor()
        val errors = buildSet {
            if (form.name.isBlank()) add(DebtError.NAME)
            if (amount == null) add(DebtError.AMOUNT)
            if (repaid == null || (amount != null && repaid > amount)) add(DebtError.REPAID)
        }
        val debt = form.toDebt()
        if (errors.isNotEmpty() || debt == null) {
            sheet.update { it.copy(errors = errors) }
            _events.trySend(DebtEditorEvent.Invalid(errors))
            return
        }
        sheet.update { it.copy(saving = true) }
        viewModelScope.launch {
            try {
                debtRepository.saveDebt(Debts.saved(form.stored, debt, LocalDate.now()))
                debtChecker.refresh()
                _events.send(DebtEditorEvent.Saved)
            } finally {
                // Saved closes the sheet, so a second tap on Save must find it closing, not saving again.
                sheet.update { it.copy(saving = it.form == form) }
            }
        }
    }

    private companion object {
        const val MAX_NAMES = 6
    }
}
