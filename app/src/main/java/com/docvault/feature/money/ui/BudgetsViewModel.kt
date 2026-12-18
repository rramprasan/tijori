package com.docvault.feature.money.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.docvault.core.datastore.SettingsRepository
import com.docvault.core.util.Money
import com.docvault.feature.money.domain.Budget
import com.docvault.feature.money.domain.BudgetRepository
import com.docvault.feature.money.domain.Budgets
import com.docvault.feature.money.domain.MoneyCategory
import com.docvault.feature.money.domain.MoneyKind
import com.docvault.feature.money.domain.MoneyRepository
import com.docvault.feature.money.work.BudgetChecker
import com.docvault.feature.reminders.domain.ReminderPreferencesRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth
import javax.inject.Inject

/** An expense category, its budget if it has one, and what it spent this month in Money's currency. */
data class BudgetCategoryRow(val category: MoneyCategory, val budget: Budget?, val spentMinor: Long)

data class BudgetsUiState(
    val isLoading: Boolean = true,
    val currencyCode: String = "",
    val rows: List<BudgetCategoryRow> = emptyList(),
) {
    /** The budgets in Money's currency, added up; the others aren't counted (D229). */
    val totalMinor: Long get() = rows.mapNotNull { row -> row.budget?.takeIf { it.currencyCode == currencyCode }?.limitMinor }.sum()
    val hasBudgets: Boolean get() = rows.any { it.budget != null }
}

/** Money → Budgets (section 17 part D): every expense category with its monthly limit. */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class BudgetsViewModel @Inject constructor(
    private val budgetRepository: BudgetRepository,
    private val budgetChecker: BudgetChecker,
    private val reminderPreferences: ReminderPreferencesRepository,
    moneyRepository: MoneyRepository,
    settingsRepository: SettingsRepository,
) : ViewModel() {

    private val today = MutableStateFlow(LocalDate.now())

    private val currency = settingsRepository.settings.map { it.defaultCurrency ?: Money.deviceCurrencyCode() }.distinctUntilChanged()

    val uiState: StateFlow<BudgetsUiState> = combine(currency, today, ::Pair).flatMapLatest { (currency, today) ->
        combine(
            moneyRepository.observeCategories(),
            budgetRepository.observeBudgets(),
            moneyRepository.observeCategoryTotals(YearMonth.from(today), currency),
        ) { categories, budgets, totals ->
            val byCategory = budgets.associateBy { it.categoryId }
            val spent = totals.filter { it.categoryId != null }.associate { it.categoryId to it.totalMinor }
            BudgetsUiState(
                isLoading = false,
                currencyCode = currency,
                rows = categories.filter { it.kind == MoneyKind.EXPENSE }.map { category ->
                    BudgetCategoryRow(category, byCategory[category.id], spent[category.id] ?: 0)
                },
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), BudgetsUiState())

    /** Null while loading; see [ReminderPreferencesRepository.notificationPermissionAsked]. */
    val notificationPermissionAsked: StateFlow<Boolean?> = reminderPreferences.notificationPermissionAsked
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun onNotificationPermissionAsked() {
        viewModelScope.launch { reminderPreferences.setNotificationPermissionAsked() }
    }

    /** The screen is shown (again): the month may have changed. */
    fun refresh() {
        today.value = LocalDate.now()
    }

    /**
     * Sets [categoryId]'s limit to the typed [amount], in Money's currency. False when it isn't an
     * amount above 0, and nothing is saved. A limit already reached counts as told (D227).
     */
    fun save(categoryId: Long, amount: String): Boolean {
        val state = uiState.value
        val limit = Money.parseToMinor(amount, state.currencyCode)?.takeIf { it > 0 } ?: return false
        val spent = state.rows.firstOrNull { it.category.id == categoryId }?.spentMinor ?: 0
        viewModelScope.launch {
            budgetRepository.setBudget(categoryId, limit, state.currencyCode, Budgets.notifiedOnAfterSave(limit, spent, LocalDate.now()))
            // A notification shown for a lower limit is no longer true.
            budgetChecker.check()
        }
        return true
    }

    fun remove(categoryId: Long) {
        viewModelScope.launch {
            budgetRepository.removeBudget(categoryId)
            budgetChecker.check()
        }
    }
}
