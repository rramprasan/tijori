package com.docvault.feature.money.ui

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.docvault.core.datastore.SettingsRepository
import com.docvault.core.util.Money
import com.docvault.feature.money.domain.CardBill
import com.docvault.feature.money.domain.CardBillRepository
import com.docvault.feature.money.domain.CardBills
import com.docvault.feature.money.domain.CardMoney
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

data class CardMoneyUiState(val money: CardMoney, val today: LocalDate)

/** A credit card's unbilled spending and bills, for its document's page (section 17 part D). */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class CardMoneyViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val cardBillRepository: CardBillRepository,
    settingsRepository: SettingsRepository,
) : ViewModel() {

    private val documentId: Long = requireNotNull(savedStateHandle["documentId"])
    private val today = MutableStateFlow(LocalDate.now())

    /** Null while loading, while Money is off and when the document isn't a credit card. */
    val uiState: StateFlow<CardMoneyUiState?> =
        combine(settingsRepository.settings.map { it.moneyEnabled }.distinctUntilChanged(), today, ::Pair)
            .flatMapLatest { (enabled, today) ->
                if (!enabled) return@flatMapLatest flowOf(null)
                cardBillRepository.observeCard(documentId, today).map { money -> money?.let { CardMoneyUiState(it, today) } }
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** The page is shown again, maybe on another day. */
    fun refresh() {
        today.value = LocalDate.now()
    }

    fun setPaymentIsSpending(on: Boolean) {
        viewModelScope.launch { cardBillRepository.setPaymentIsSpending(documentId, on) }
    }
}

enum class StatementError { AMOUNT, DUE_DATE }

/**
 * What a card's statement says. Text stays as typed.
 * @property recordedMinor what was recorded on the card for it, to compare with.
 */
data class StatementSheet(
    val bill: CardBill,
    val currencyCode: String,
    val amount: String,
    val dueDate: LocalDate?,
    val recordedMinor: Long,
    val errors: Set<StatementError> = emptySet(),
    val saving: Boolean = false,
) {
    val isNew: Boolean get() = bill.needsAmount
    val lastDueDate: LocalDate get() = CardBills.lastDueDateOf(bill.statementDate, bill.card.statementDay)
}

/** The "Card statement" sheet, from the Due list and from a card's page (section 17 part D). */
@HiltViewModel
class CardStatementViewModel @Inject constructor(
    private val cardBillRepository: CardBillRepository,
    private val settingsRepository: SettingsRepository,
) : ViewModel() {

    private val sheetState = FormState<StatementSheet?>(null)

    /** Null = closed. Compose state (see [FormState]): read it in composition. */
    val sheet: StatementSheet? get() = sheetState.value

    private val _saved = Channel<Unit>(Channel.BUFFERED)

    /** The statement was saved: the sheet can close. */
    val saved: Flow<Unit> = _saved.receiveAsFlow()

    fun open(bill: CardBill) {
        viewModelScope.launch {
            val currency = bill.statement?.currencyCode ?: settingsRepository.defaultCurrencyCode()
            sheetState.value = StatementSheet(
                bill = bill,
                currencyCode = currency,
                amount = bill.statement?.let { Money.toInput(it.amountMinor, currency) }.orEmpty(),
                dueDate = bill.dueDate,
                recordedMinor = cardBillRepository.recordedSpending(bill.card.documentId, bill.statementDate, currency),
            )
        }
    }

    fun close() {
        sheetState.value = null
    }

    fun update(transform: (StatementSheet) -> StatementSheet) =
        sheetState.update { current -> current?.let(transform)?.copy(errors = emptySet()) }

    fun save() {
        val sheet = sheet ?: return
        // 0 is an answer too: nothing to pay.
        val amount = Money.parseToMinor(sheet.amount, sheet.currencyCode)?.takeIf { it >= 0 }
        val due = sheet.dueDate?.takeIf { it > sheet.bill.statementDate && it <= sheet.lastDueDate }
        if (amount == null || due == null) {
            sheetState.value = sheet.copy(
                errors = setOfNotNull(StatementError.AMOUNT.takeIf { amount == null }, StatementError.DUE_DATE.takeIf { due == null }),
            )
            return
        }
        write(sheet) { cardBillRepository.saveStatement(sheet.bill.card.documentId, sheet.bill.statementDate, due, amount) }
    }

    fun nothingToPay() {
        val sheet = sheet ?: return
        write(sheet) { cardBillRepository.settle(sheet.bill.card.documentId, sheet.bill.statementDate, sheet.bill.dueDate) }
    }

    private fun write(sheet: StatementSheet, block: suspend () -> Unit) {
        if (sheet.saving) return
        sheetState.value = sheet.copy(saving = true)
        viewModelScope.launch {
            try {
                block()
                _saved.send(Unit)
            } finally {
                sheetState.update { it?.copy(saving = false) }
            }
        }
    }
}
