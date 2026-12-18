package com.docvault.feature.money.ui

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.docvault.feature.money.domain.MoneyAccount
import com.docvault.feature.money.domain.MoneyCategory
import com.docvault.feature.money.domain.MoneyRepository
import com.docvault.feature.money.domain.MoneyTransaction
import com.docvault.feature.money.domain.TransactionFilter
import com.docvault.feature.money.domain.TransactionKind
import com.docvault.feature.people.domain.Person
import com.docvault.feature.people.domain.PersonFilter
import com.docvault.feature.people.domain.PersonRepository
import com.docvault.navigation.TransactionListRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth
import javax.inject.Inject

/** The filters of All transactions. [person] is offered only when family members exist. */
data class TransactionListFilters(
    val month: YearMonth,
    val query: String = "",
    val kind: TransactionKind? = null,
    val categoryId: Long? = null,
    val accountId: Long? = null,
    val person: PersonFilter = PersonFilter.Everyone,
) {
    val anyBesidesMonth: Boolean
        get() = query.isNotBlank() || kind != null || categoryId != null || accountId != null || person != PersonFilter.Everyone
}

data class TransactionListUiState(
    val isLoading: Boolean = true,
    val filters: TransactionListFilters,
    val today: LocalDate = LocalDate.now(),
    val transactions: List<MoneyTransaction> = emptyList(),
    val categories: List<MoneyCategory> = emptyList(),
    val accounts: List<MoneyAccount> = emptyList(),
    val people: List<Person> = emptyList(),
) {
    val canGoForward: Boolean get() = filters.month < YearMonth.from(today)

    /** Money out and in of what the list shows (transfers count in neither). */
    val moneyOut: List<CurrencySum> get() = sums(TransactionKind.EXPENSE)
    val moneyIn: List<CurrencySum> get() = sums(TransactionKind.INCOME)

    private fun sums(kind: TransactionKind): List<CurrencySum> = transactions
        .filter { it.kind == kind }
        .groupBy { it.currencyCode }
        .map { (currency, entries) -> CurrencySum(currency, entries.sumOf { it.amountMinor }) }
}

/** A sum per currency: amounts in different currencies never add up (D158). */
data class CurrencySum(val currencyCode: String, val minor: Long)

sealed interface TransactionListEvent {
    /** Deleted by a swipe: offer Undo. */
    data class Deleted(val transaction: MoneyTransaction) : TransactionListEvent
}

/** Money → All transactions (section 17): a month, searched and filtered; swipe to delete with Undo. */
@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
@HiltViewModel
class TransactionListViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val moneyRepository: MoneyRepository,
    personRepository: PersonRepository,
) : ViewModel() {

    private val route = savedStateHandle.toRoute<TransactionListRoute>()

    private val filters = MutableStateFlow(
        TransactionListFilters(
            month = YearMonth.of(route.year, route.month),
            kind = route.kind?.let { name -> TransactionKind.entries.firstOrNull { it.name == name } },
            categoryId = route.categoryId,
            person = PersonFilter.of(
                personId = route.personId?.takeIf { it != TransactionListRoute.NO_PERSON },
                sharedOnly = route.personId == TransactionListRoute.NO_PERSON,
            ),
        ),
    )

    /** Typing waits a moment before the query runs; the other filters apply at once. */
    private val queryFilter: Flow<TransactionFilter> = combine(
        filters.map { it.copy(query = "") }.distinctUntilChanged(),
        filters.map { it.query.trim() }.distinctUntilChanged().debounce(QUERY_DEBOUNCE_MS),
    ) { other, query ->
        TransactionFilter(
            from = other.month.atDay(1),
            to = other.month.atEndOfMonth(),
            kind = other.kind,
            categoryId = other.categoryId,
            accountId = other.accountId,
            person = other.person,
            query = query.ifEmpty { null },
        )
    }

    private val transactions = queryFilter.flatMapLatest(moneyRepository::observeTransactions)

    val uiState: StateFlow<TransactionListUiState> = combine(
        filters,
        transactions,
        moneyRepository.observeCategories(),
        moneyRepository.observeAccounts(),
        personRepository.observeAll(),
    ) { filters, transactions, categories, accounts, people ->
        TransactionListUiState(
            isLoading = false,
            filters = filters.copy(person = filters.person.validIn(people)),
            transactions = transactions,
            categories = categories,
            accounts = accounts,
            people = people,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TransactionListUiState(filters = filters.value))

    private val _events = Channel<TransactionListEvent>(Channel.BUFFERED)
    val events: Flow<TransactionListEvent> = _events.receiveAsFlow()

    fun setQuery(query: String) = filters.update { it.copy(query = query) }

    /** A category belongs to one kind, so picking another kind drops a category of the other. */
    fun setKind(kind: TransactionKind?) = filters.update { current ->
        val category = uiState.value.categories.firstOrNull { it.id == current.categoryId }
        val keepCategory = when {
            kind == null -> true
            current.categoryId == TransactionFilter.NO_CATEGORY -> kind != TransactionKind.TRANSFER
            else -> category != null && kind.categoryKind == category.kind
        }
        current.copy(kind = kind, categoryId = current.categoryId.takeIf { keepCategory })
    }

    fun setCategory(id: Long?) = filters.update { it.copy(categoryId = id) }

    fun setAccount(id: Long?) = filters.update { it.copy(accountId = id) }

    fun setPerson(person: PersonFilter) = filters.update { it.copy(person = person) }

    fun clearFilters() = filters.update { TransactionListFilters(month = it.month) }

    fun previousMonth() = filters.update { it.copy(month = it.month.minusMonths(1)) }

    fun nextMonth() = filters.update { if (it.month < YearMonth.now()) it.copy(month = it.month.plusMonths(1)) else it }

    fun delete(transaction: MoneyTransaction) {
        viewModelScope.launch {
            moneyRepository.deleteTransaction(transaction.id)?.let { _events.send(TransactionListEvent.Deleted(it)) }
        }
    }

    fun undoDelete(transaction: MoneyTransaction) {
        viewModelScope.launch { moneyRepository.restoreTransaction(transaction) }
    }

    private companion object {
        const val QUERY_DEBOUNCE_MS = 250L
    }
}
