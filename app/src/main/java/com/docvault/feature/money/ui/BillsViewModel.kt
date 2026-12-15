package com.docvault.feature.money.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.docvault.core.datastore.SettingsRepository
import com.docvault.core.util.Money
import com.docvault.feature.money.domain.BillTotal
import com.docvault.feature.money.domain.Commitment
import com.docvault.feature.money.domain.CommitmentFrequency
import com.docvault.feature.money.domain.CommitmentRepository
import com.docvault.feature.money.domain.DueStatus
import com.docvault.feature.money.domain.MoneyDue
import com.docvault.feature.money.domain.MoneyDues
import com.docvault.feature.money.work.MoneyDueChecker
import com.docvault.feature.reminders.domain.ReminderPreferencesRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

/** The parts of the list, in order. */
enum class BillGroup { ACTIVE, PAUSED, ENDED }

/**
 * One bill in the list.
 * @property next its first due from today on that isn't paid or skipped; null when paused or ended.
 * @property skipped the latest skipped due of this month or later: that skip can still be undone.
 */
data class BillRow(
    val bill: Commitment,
    val group: BillGroup,
    val next: MoneyDue? = null,
    val overdue: List<MoneyDue> = emptyList(),
    val skipped: MoneyDue? = null,
)

data class BillsUiState(
    val isLoading: Boolean = true,
    val today: LocalDate = LocalDate.now(),
    val currencyCode: String = "",
    val rows: Map<BillGroup, List<BillRow>> = emptyMap(),
    /** What the active ones cost in a month. */
    val total: BillTotal = BillTotal(),
    /** Some of the counted ones aren't monthly: the total says they are spread over their months. */
    val totalIsSpread: Boolean = false,
    val pendingDelete: Commitment? = null,
)

/** Bills & subscriptions (section 17 part B): every commitment, its next due and the monthly total. */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class BillsViewModel @Inject constructor(
    private val commitmentRepository: CommitmentRepository,
    private val dueChecker: MoneyDueChecker,
    private val reminderPreferences: ReminderPreferencesRepository,
    settingsRepository: SettingsRepository,
) : ViewModel() {

    private val today = MutableStateFlow(LocalDate.now())
    private val pendingDelete = MutableStateFlow<Commitment?>(null)

    val uiState: StateFlow<BillsUiState> = today.flatMapLatest { today ->
        combine(
            commitmentRepository.observeCommitments(),
            commitmentRepository.observeDues(today),
            settingsRepository.settings,
            pendingDelete,
        ) { bills, dues, settings, pending ->
            val currency = settings.defaultCurrency ?: Money.deviceCurrencyCode()
            val duesByBill = dues.groupBy { it.commitment.id }
            val rows = bills.map { row(it, duesByBill[it.id].orEmpty(), today) }
            BillsUiState(
                isLoading = false,
                today = today,
                currencyCode = currency,
                rows = rows.groupBy { it.group }.toSortedMap(),
                total = MoneyDues.monthlyTotal(bills, currency, today),
                totalIsSpread = rows.any { row ->
                    row.group == BillGroup.ACTIVE && row.bill.frequency != CommitmentFrequency.MONTHLY &&
                        row.bill.fixedAmountMinor != null && row.bill.currencyCode == currency
                },
                pendingDelete = pending,
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), BillsUiState())

    private fun row(bill: Commitment, dues: List<MoneyDue>, today: LocalDate): BillRow {
        val overdue = dues.filter { it.status == DueStatus.OVERDUE }
        val group = when {
            !bill.isActive -> BillGroup.PAUSED
            overdue.isEmpty() && MoneyDues.nextOnOrAfter(bill, today) == null -> BillGroup.ENDED
            else -> BillGroup.ACTIVE
        }
        return BillRow(
            bill = bill,
            group = group,
            next = dues.firstOrNull { it.isPending && it.dueDate >= today },
            overdue = overdue,
            skipped = dues.lastOrNull { it.status == DueStatus.SKIPPED && it.dueDate >= today.withDayOfMonth(1) },
        )
    }

    /** Null while loading; see [ReminderPreferencesRepository.notificationPermissionAsked]. */
    val notificationPermissionAsked: StateFlow<Boolean?> = reminderPreferences.notificationPermissionAsked
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun onNotificationPermissionAsked() {
        viewModelScope.launch { reminderPreferences.setNotificationPermissionAsked() }
    }

    /** The screen is shown (again): the day may have changed. */
    fun refresh() {
        today.value = LocalDate.now()
    }

    fun setActive(bill: Commitment, active: Boolean) = change { setActive(bill.id, active) }

    fun undoSkip(due: MoneyDue) = change { unskipDue(due.commitment.id, due.dueDate) }

    fun requestDelete(bill: Commitment) {
        pendingDelete.value = bill
    }

    fun dismissDelete() {
        pendingDelete.value = null
    }

    /** Its payments stay as ordinary entries. */
    fun confirmDelete() {
        val bill = pendingDelete.value ?: return
        pendingDelete.value = null
        change { deleteCommitment(bill.id) }
    }

    private fun change(block: suspend CommitmentRepository.() -> Unit) {
        viewModelScope.launch {
            commitmentRepository.block()
            dueChecker.refresh()
        }
    }
}
