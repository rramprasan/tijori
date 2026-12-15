package com.docvault.feature.home.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.docvault.core.datastore.SettingsRepository
import com.docvault.core.util.Money
import com.docvault.feature.cards.domain.Card
import com.docvault.feature.cards.domain.CardRepository
import com.docvault.feature.categories.domain.Category
import com.docvault.feature.categories.domain.CategoryRepository
import com.docvault.feature.documents.domain.Attachment
import com.docvault.feature.documents.domain.Document
import com.docvault.feature.documents.domain.DocumentRepository
import com.docvault.feature.documents.domain.ExpiryStatus
import com.docvault.feature.money.domain.BillTotal
import com.docvault.feature.money.domain.CommitmentRepository
import com.docvault.feature.money.domain.DueStatus
import com.docvault.feature.money.domain.MoneyDues
import com.docvault.feature.money.domain.MoneyRepository
import com.docvault.feature.people.domain.Person
import com.docvault.feature.people.domain.PersonFilter
import com.docvault.feature.people.domain.PersonRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth
import javax.inject.Inject

data class HomeUiState(
    val isLoading: Boolean = true,
    val today: LocalDate = LocalDate.now(),
    /** Already expired or expiring within [ExpiryStatus.SOON_DAYS] days, soonest first. */
    val expiringSoon: List<Document> = emptyList(),
    /** Every category; [Category.documentCount] counts only [personFilter]'s documents. */
    val categories: List<Category> = emptyList(),
    val recent: List<Document> = emptyList(),
    val favorites: List<Document> = emptyList(),
    /** First attachment per document id, for thumbnails. */
    val covers: Map<Long, Attachment> = emptyMap(),
    /** Card details by document id (section 13): card rows show "•• 4821 · Visa credit". */
    val cards: Map<Long, Card> = emptyMap(),
    /** Documents shown (those of [personFilter]). */
    val documentCount: Int = 0,
    /** All documents, whoever they belong to (the empty-vault hero shows only when this is 0). */
    val totalDocumentCount: Int = 0,
    /** Family members (section 14); the person row shows only when there is at least one. */
    val people: List<Person> = emptyList(),
    val personFilter: PersonFilter = PersonFilter.Everyone,
    /** Section 17: this month's spending ([personFilter]'s), while Money is on; null when it is off. */
    val money: HomeMoney? = null,
    /** Section 17, D138: "Track bills and EMIs too?" — once, while Money is off. */
    val showMoneyPrompt: Boolean = false,
) {
    val categoriesById: Map<Long, Category> = categories.associateBy { it.id }
    val peopleById: Map<Long, Person> = people.associateBy { it.id }

    /** Documents whose expiry / due date has passed (summary header). */
    val expiredCount: Int = expiringSoon.count { it.expiryDate?.isBefore(today) == true }

    /** Documents expiring today or within the next [ExpiryStatus.SOON_DAYS] days (summary header). */
    val expiringCount: Int = expiringSoon.size - expiredCount
}

/**
 * Home's money card (section 17): spent this month, in Money's currency (D143).
 * @property dueThisWeek what is still to pay today and in the six days after it, auto-debits too.
 * @property overdueCount bills with an overdue due; they aren't in [dueThisWeek].
 */
data class HomeMoney(
    val spentMinor: Long,
    val currencyCode: String,
    val transactionCount: Int,
    val dueThisWeek: BillTotal = BillTotal(),
    val overdueCount: Int = 0,
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class HomeViewModel @Inject constructor(
    categoryRepository: CategoryRepository,
    documentRepository: DocumentRepository,
    personRepository: PersonRepository,
    cardRepository: CardRepository,
    private val settingsRepository: SettingsRepository,
    moneyRepository: MoneyRepository,
    commitmentRepository: CommitmentRepository,
) : ViewModel() {

    /** Whose documents Home shows (D102: this screen only, not saved; Everyone after a restart). */
    private val personFilter = MutableStateFlow<PersonFilter>(PersonFilter.Everyone)

    private data class Lookups(
        val categories: List<Category>,
        val covers: Map<Long, Attachment>,
        val people: List<Person>,
        val cards: Map<Long, Card>,
    )

    private val lookups: Flow<Lookups> = combine(
        categoryRepository.observeAll(),
        documentRepository.observeCoverAttachments(),
        personRepository.observeAll(),
        cardRepository.observeAll(),
        ::Lookups,
    )

    /** Money's card (on) or prompt (off, not dismissed yet), for Home's person filter. */
    private val money: Flow<Pair<HomeMoney?, Boolean>> = combine(
        settingsRepository.settings,
        settingsRepository.moneyPromptDismissed,
        personFilter,
        ::Triple,
    ).flatMapLatest { (settings, dismissed, filter) ->
        if (settings.moneyEnabled) {
            val currency = settings.defaultCurrency ?: Money.deviceCurrencyCode()
            val today = LocalDate.now()
            combine(
                moneyRepository.observeTotals(YearMonth.from(today), currency, filter),
                commitmentRepository.observeDues(today),
            ) { totals, all ->
                val dues = all.filter { it.isPending && filter.matches(it.commitment.personId) }
                HomeMoney(
                    spentMinor = totals.expenseMinor,
                    currencyCode = currency,
                    transactionCount = totals.transactionCount,
                    dueThisWeek = MoneyDues.total(
                        dues.filter { it.dueDate >= today && it.dueDate < today.plusDays(MoneyDues.WEEK_DAYS) },
                        currency,
                    ),
                    overdueCount = dues.filter { it.status == DueStatus.OVERDUE }.distinctBy { it.commitment.id }.size,
                ) to false
            }
        } else {
            flowOf(null to !dismissed)
        }
    }

    /**
     * Everything is worked out from all documents (newest change first) in memory, so one person
     * filter applies to the stats, each list and the category counts alike. "Today" is read on
     * every change, so the lists are right after midnight.
     */
    val uiState: StateFlow<HomeUiState> = combine(
        documentRepository.observeAll(),
        lookups,
        personFilter,
        money,
    ) { all, (categories, covers, people, cards), requested, (money, moneyPrompt) ->
        val today = LocalDate.now()
        val filter = requested.validIn(people)
        val documents = all.filter { filter.matches(it.personId) }
        val soonLimit = today.plusDays(ExpiryStatus.SOON_DAYS)
        val counts = if (filter == PersonFilter.Everyone) null else documents.groupingBy { it.categoryId }.eachCount()
        HomeUiState(
            isLoading = false,
            today = today,
            expiringSoon = documents
                .filter { doc -> doc.expiryDate?.let { it <= soonLimit } == true }
                .sortedWith(compareBy<Document> { it.expiryDate }.thenBy(String.CASE_INSENSITIVE_ORDER) { it.title }),
            categories = if (counts == null) categories else categories.map { it.copy(documentCount = counts[it.id] ?: 0) },
            recent = documents.take(RECENT_LIMIT),
            favorites = documents.filter { it.isFavorite },
            covers = covers,
            cards = cards,
            documentCount = documents.size,
            totalDocumentCount = all.size,
            people = people,
            personFilter = filter,
            money = money,
            showMoneyPrompt = moneyPrompt && all.isNotEmpty(),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState())

    fun setPersonFilter(filter: PersonFilter) {
        personFilter.value = filter
    }

    /** "Not now", or the prompt led to Settings: it doesn't come back (D138). */
    fun dismissMoneyPrompt() {
        viewModelScope.launch { settingsRepository.setMoneyPromptDismissed() }
    }

    private companion object {
        const val RECENT_LIMIT = 10
    }
}
