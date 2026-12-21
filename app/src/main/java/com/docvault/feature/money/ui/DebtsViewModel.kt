package com.docvault.feature.money.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.docvault.core.datastore.SettingsRepository
import com.docvault.core.util.Money
import com.docvault.feature.money.domain.Debt
import com.docvault.feature.money.domain.DebtDirection
import com.docvault.feature.money.domain.DebtRepository
import com.docvault.feature.money.domain.DebtTotals
import com.docvault.feature.money.domain.Debts
import com.docvault.feature.money.work.DebtChecker
import com.docvault.feature.reminders.domain.ReminderPreferencesRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

data class DebtsUiState(
    val isLoading: Boolean = true,
    /** Money's currency: only debts in it add up (D237). */
    val currencyCode: String = "",
    val today: LocalDate = LocalDate.now(),
    val totals: DebtTotals = DebtTotals(),
    val owedToYou: List<Debt> = emptyList(),
    val youOwe: List<Debt> = emptyList(),
    val settled: List<Debt> = emptyList(),
) {
    val isEmpty: Boolean get() = owedToYou.isEmpty() && youOwe.isEmpty() && settled.isEmpty()

    /** An open one has a day to be reminded on: notifications matter. */
    val hasReminders: Boolean get() = (owedToYou + youOwe).any { it.remindOn != null }
}

/** What a typed repayment was. */
enum class RepayResult { SAVED, EMPTY, TOO_MUCH }

sealed interface DebtsEvent {
    /** Settled with "Settle": offer Undo with [before]. */
    data class Settled(val before: Debt) : DebtsEvent

    /** Deleted: offer Undo, which puts [debt] back. */
    data class Deleted(val debt: Debt) : DebtsEvent
}

/** Money → Lend & borrow (section 17 part D): what is owed each way, and the settled ones. */
@HiltViewModel
class DebtsViewModel @Inject constructor(
    private val debtRepository: DebtRepository,
    private val debtChecker: DebtChecker,
    private val reminderPreferences: ReminderPreferencesRepository,
    settingsRepository: SettingsRepository,
) : ViewModel() {

    private val today = MutableStateFlow(LocalDate.now())

    private val currency = settingsRepository.settings.map { it.defaultCurrency ?: Money.deviceCurrencyCode() }.distinctUntilChanged()

    val uiState: StateFlow<DebtsUiState> = combine(debtRepository.observeDebts(), currency, today) { debts, currency, today ->
        DebtsUiState(
            isLoading = false,
            currencyCode = currency,
            today = today,
            totals = Debts.totals(debts, currency),
            owedToYou = Debts.open(debts, DebtDirection.LENT, today),
            youOwe = Debts.open(debts, DebtDirection.BORROWED, today),
            settled = Debts.settled(debts),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DebtsUiState())

    /** Null while loading; see [ReminderPreferencesRepository.notificationPermissionAsked]. */
    val notificationPermissionAsked: StateFlow<Boolean?> = reminderPreferences.notificationPermissionAsked
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _events = Channel<DebtsEvent>(Channel.BUFFERED)
    val events: Flow<DebtsEvent> = _events.receiveAsFlow()

    fun onNotificationPermissionAsked() {
        viewModelScope.launch { reminderPreferences.setNotificationPermissionAsked() }
    }

    /** The screen is shown (again): the day may have changed. */
    fun refresh() {
        today.value = LocalDate.now()
    }

    /** "Got back" / "Paid back": adds the typed [amount] to what came back. All of it settles the debt. */
    fun repay(debt: Debt, amount: String): RepayResult {
        val minor = Money.parseToMinor(amount, debt.currencyCode)?.takeIf { it > 0 } ?: return RepayResult.EMPTY
        if (minor > debt.leftMinor) return RepayResult.TOO_MUCH
        save(Debts.repay(debt, minor, LocalDate.now()))
        return RepayResult.SAVED
    }

    fun settle(debt: Debt) {
        save(Debts.settle(debt, LocalDate.now()))
        _events.trySend(DebtsEvent.Settled(debt))
    }

    fun reopen(debt: Debt) = save(Debts.reopen(debt))

    fun delete(debt: Debt) {
        viewModelScope.launch {
            debtRepository.deleteDebt(debt.id)
            debtChecker.refresh()
            _events.send(DebtsEvent.Deleted(debt))
        }
    }

    /** Undo of [settle] or [delete]: [debt] comes back as it was, with its id. */
    fun putBack(debt: Debt) = save(debt)

    private fun save(debt: Debt) {
        viewModelScope.launch {
            debtRepository.saveDebt(debt)
            // A settled one's reminder goes away; one shown says what is left now.
            debtChecker.refresh()
        }
    }
}
