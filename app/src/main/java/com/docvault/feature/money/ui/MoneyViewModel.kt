package com.docvault.feature.money.ui

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.docvault.core.datastore.SettingsRepository
import com.docvault.core.util.Money
import com.docvault.feature.money.domain.CategoryTotal
import com.docvault.feature.money.domain.MoneyRepository
import com.docvault.feature.money.domain.MoneyTotals
import com.docvault.feature.money.domain.MoneyTransaction
import com.docvault.feature.money.domain.TransactionFilter
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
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
) {
    val canGoForward: Boolean get() = month < YearMonth.from(today)
}

/** The Money tab (section 17 part A): a month's summary, where it went and what was recorded. */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class MoneyViewModel @Inject constructor(
    private val savedStateHandle: SavedStateHandle,
    private val moneyRepository: MoneyRepository,
    private val settingsRepository: SettingsRepository,
) : ViewModel() {

    private val month: StateFlow<YearMonth> = savedStateHandle.getStateFlow(KEY_MONTH, YearMonth.now().toString())
        .map(YearMonth::parse)
        .stateIn(viewModelScope, SharingStarted.Eagerly, YearMonth.now())

    private data class MonthData(
        val totals: MoneyTotals,
        val previous: MoneyTotals,
        val categories: List<CategoryTotal>,
        val transactions: List<MoneyTransaction>,
    )

    private val monthData = month.flatMapLatest { month ->
        combine(
            moneyRepository.observeTotals(month),
            moneyRepository.observeTotals(month.minusMonths(1)),
            moneyRepository.observeCategoryTotals(month),
            moneyRepository.observeTransactions(TransactionFilter.forMonth(month)),
            ::MonthData,
        ).map { month to it }
    }

    /** Whether Money is on, and its currency: the Settings one, else the phone's (D143). */
    private val currency = settingsRepository.settings.map { it.moneyEnabled to (it.defaultCurrency ?: Money.deviceCurrencyCode()) }

    val uiState: StateFlow<MoneyUiState> = combine(monthData, currency) { (month, data), (enabled, currency) ->
        MoneyUiState(
            isLoading = false,
            enabled = enabled,
            month = month,
            today = LocalDate.now(),
            currencyCode = currency,
            totals = data.totals,
            previousTotals = data.previous,
            whereItWent = bars(data.categories),
            transactions = data.transactions,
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
        viewModelScope.launch { settingsRepository.setMoneyEnabled(true) }
    }

    private companion object {
        const val KEY_MONTH = "money_month"
        const val TOP_CATEGORIES = 5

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
