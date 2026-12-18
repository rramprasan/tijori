package com.docvault.feature.money.ui

import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.docvault.core.datastore.SettingsRepository
import com.docvault.core.util.Money
import com.docvault.feature.money.data.MoneyCsvExporter
import com.docvault.feature.money.domain.MoneyReports
import com.docvault.feature.money.domain.MoneyRepository
import com.docvault.feature.money.domain.MonthReport
import com.docvault.feature.money.domain.ReportPeriod
import com.docvault.feature.money.domain.TransactionFilter
import com.docvault.feature.money.domain.YearReport
import com.docvault.feature.people.domain.Person
import com.docvault.feature.people.domain.PersonRepository
import com.docvault.navigation.MoneyReportRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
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
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth
import javax.inject.Inject

/** [month] or [year] is set, as [period] says; both are null while loading or with Money off. */
data class MoneyReportUiState(
    val isLoading: Boolean = true,
    val enabled: Boolean = true,
    val period: ReportPeriod,
    val today: LocalDate = LocalDate.now(),
    val currencyCode: String = "",
    val month: MonthReport? = null,
    val year: YearReport? = null,
    /** Empty = nothing about people shows. */
    val people: List<Person> = emptyList(),
) {
    val canGoForward: Boolean
        get() = when (period) {
            is ReportPeriod.Month -> period.month < YearMonth.from(today)
            is ReportPeriod.Year -> period.year < today.year
        }

    val entryCount: Int get() = month?.entryCount ?: year?.entryCount ?: 0
}

sealed interface MoneyReportEvent {
    data class Exported(val entries: Int) : MoneyReportEvent
    data object ExportFailed : MoneyReportEvent
}

/** Money → Reports (section 17 part D): a month or a year added up, and its export. */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class MoneyReportViewModel @Inject constructor(
    private val savedStateHandle: SavedStateHandle,
    private val exporter: MoneyCsvExporter,
    moneyRepository: MoneyRepository,
    settingsRepository: SettingsRepository,
    personRepository: PersonRepository,
) : ViewModel() {

    /** The month shown; in the year view its year, so switching between the two keeps the place. */
    private data class Selection(val month: YearMonth, val isYear: Boolean) {
        val period: ReportPeriod get() = if (isYear) ReportPeriod.Year(month.year) else ReportPeriod.Month(month)
    }

    private val selection = MutableStateFlow(
        Selection(
            month = savedStateHandle.get<String>(KEY_MONTH)?.let(YearMonth::parse)
                ?: savedStateHandle.toRoute<MoneyReportRoute>().let { YearMonth.of(it.year, it.month) },
            isYear = savedStateHandle[KEY_IS_YEAR] ?: false,
        ),
    )

    private data class Setup(val enabled: Boolean, val currencyCode: String)

    private val setup = settingsRepository.settings
        .map { Setup(it.moneyEnabled, it.defaultCurrency ?: Money.deviceCurrencyCode()) }
        .distinctUntilChanged()

    val uiState: StateFlow<MoneyReportUiState> = combine(selection, setup, ::Pair).flatMapLatest { (selection, setup) ->
        val period = selection.period
        val base = MoneyReportUiState(isLoading = false, enabled = setup.enabled, period = period, currencyCode = setup.currencyCode)
        if (!setup.enabled) return@flatMapLatest flowOf(base)
        when (period) {
            is ReportPeriod.Month -> combine(
                // The month before too, to compare with.
                moneyRepository.observeTransactions(TransactionFilter(period.month.minusMonths(1).atDay(1), period.to)),
                personRepository.observeAll(),
            ) { entries, people -> base.copy(month = MoneyReports.month(period.month, entries, setup.currencyCode), people = people) }
            is ReportPeriod.Year -> moneyRepository.observeTransactions(TransactionFilter(period.from, period.to))
                .map { base.copy(year = MoneyReports.year(period.year, it, setup.currencyCode)) }
        }
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MoneyReportUiState(period = selection.value.period))

    private val _events = Channel<MoneyReportEvent>(Channel.BUFFERED)
    val events: Flow<MoneyReportEvent> = _events.receiveAsFlow()

    fun showMonth() = select(selection.value.copy(isYear = false))

    fun openMonth(month: YearMonth) = select(Selection(month, isYear = false))

    fun showYear() = select(selection.value.copy(isYear = true))

    fun previous() = move(-1)

    fun next() = move(1)

    private fun move(step: Long) {
        val current = selection.value
        select(current.copy(month = if (current.isYear) current.month.plusYears(step) else current.month.plusMonths(step)))
    }

    /** Nothing after this month, as on the Money tab. */
    private fun select(wanted: Selection) {
        val selected = wanted.copy(month = minOf(wanted.month, YearMonth.now()))
        savedStateHandle[KEY_MONTH] = selected.month.toString()
        savedStateHandle[KEY_IS_YEAR] = selected.isYear
        selection.value = selected
    }

    /** "Tijori-money-2026-12.csv" or "Tijori-money-2026.csv". */
    fun suggestedFileName(): String = when (val period = selection.value.period) {
        is ReportPeriod.Month -> "Tijori-money-${period.month}.csv"
        is ReportPeriod.Year -> "Tijori-money-${period.year}.csv"
    }

    /** [target] null = the picker was closed. The period can't change while it is open, and is kept if the app is closed meanwhile. */
    fun onExportTargetPicked(target: Uri?) {
        if (target == null) return
        val period = selection.value.period
        viewModelScope.launch {
            val written = exporter.export(target, period)
            _events.send(if (written == null) MoneyReportEvent.ExportFailed else MoneyReportEvent.Exported(written))
        }
    }

    private companion object {
        const val KEY_MONTH = "report_month"
        const val KEY_IS_YEAR = "report_is_year"
    }
}
