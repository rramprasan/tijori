package com.docvault.feature.documents.ui.list

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.docvault.core.util.CalendarPeriods
import com.docvault.feature.cards.domain.Card
import com.docvault.feature.cards.domain.CardRepository
import com.docvault.feature.categories.domain.Category
import com.docvault.feature.categories.domain.CategoryRepository
import com.docvault.feature.documents.domain.Attachment
import com.docvault.feature.documents.domain.Document
import com.docvault.feature.documents.domain.DocumentRepository
import com.docvault.feature.people.domain.Person
import com.docvault.feature.people.domain.PersonFilter
import com.docvault.feature.people.domain.PersonRepository
import com.docvault.navigation.DocumentListRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate
import java.util.Locale
import javax.inject.Inject

enum class DocumentSort { RECENTLY_ADDED, TITLE, EXPIRY_DATE }

enum class DocumentFilter { HAS_EXPIRY, EXPIRED, FAVORITES }

/** Headers of the expiry-sorted list, in display order (calendar-based, like the Reminders tab). */
enum class ExpiryGroup { EXPIRED, THIS_WEEK, THIS_MONTH, LATER, NO_DATE }

/** A run of documents under one header; [header] is null when the list isn't sorted by expiry. */
data class DocumentGroup(val header: ExpiryGroup?, val documents: List<Document>)

/** A category tab above the list (section 16): the category and how many documents it would show. */
data class CategoryTab(val category: Category, val count: Int)

data class DocumentListUiState(
    val isLoading: Boolean = true,
    val categoryId: Long? = null,
    val favoritesOnly: Boolean = false,
    /** Name of [categoryId]'s category, once loaded. */
    val categoryName: String? = null,
    val sort: DocumentSort = DocumentSort.RECENTLY_ADDED,
    val filters: Set<DocumentFilter> = emptySet(),
    /** Documents after filtering and sorting. */
    val documents: List<Document> = emptyList(),
    /** [documents] split under headers when sorted by expiry date; otherwise one group without a header. */
    val groups: List<DocumentGroup> = emptyList(),
    /** How many documents there are before the filter chips apply (to tell "empty" from "filtered out"). */
    val unfilteredCount: Int = 0,
    val categoriesById: Map<Long, Category> = emptyMap(),
    val covers: Map<Long, Attachment> = emptyMap(),
    /** Card details by document id (section 13). */
    val cards: Map<Long, Card> = emptyMap(),
    val today: LocalDate = LocalDate.now(),
    /** Family members (section 14); the person chips show only when there is at least one. */
    val people: List<Person> = emptyList(),
    val personFilter: PersonFilter = PersonFilter.Everyone,
    /** Category tabs show when the list isn't already one category (the Documents tab, favorites…). */
    val showTabs: Boolean = false,
    /** Categories with documents after the person filter and filters, plus the selected one. */
    val tabs: List<CategoryTab> = emptyList(),
    /** The selected category tab; null = All. */
    val selectedTabId: Long? = null,
    /** Documents on the All tab (after the person filter and filters). */
    val allCount: Int = 0,
    /** Documents for the person filter, before filters and tabs: the count next to the title. */
    val totalCount: Int = 0,
) {
    val peopleById: Map<Long, Person> = people.associateBy { it.id }

    /** A new document added from this list starts with the filtered person. */
    val filteredPersonId: Long? get() = (personFilter as? PersonFilter.Of)?.personId
}

/**
 * Documents of one category, favorites, or all of them, with sort and filter chips.
 * Used by [DocumentListRoute] and by the Documents tab (no arguments = all documents).
 * Sort and filters survive rotation and process death via [SavedStateHandle].
 */
@HiltViewModel
class DocumentListViewModel @Inject constructor(
    private val savedStateHandle: SavedStateHandle,
    categoryRepository: CategoryRepository,
    documentRepository: DocumentRepository,
    personRepository: PersonRepository,
    cardRepository: CardRepository,
) : ViewModel() {

    // On the Documents tab there are no arguments, so every property keeps its default.
    private val route: DocumentListRoute = savedStateHandle.toRoute<DocumentListRoute>()

    // The route only picks the starting sort / filter; the user's changes are kept from then on.
    private val sort = savedStateHandle.getStateFlow(
        KEY_SORT,
        if (route.sortByExpiry) DocumentSort.EXPIRY_DATE.name else DocumentSort.RECENTLY_ADDED.name,
    )
    private val filters = savedStateHandle.getStateFlow(
        KEY_FILTERS,
        if (route.expiredOnly) arrayListOf(DocumentFilter.EXPIRED.name) else arrayListOf(),
    )

    /** The selected category tab's id; [ALL_TAB] = All. Starts on All every time the list opens fresh. */
    private val tab = savedStateHandle.getStateFlow(KEY_TAB, ALL_TAB)

    /** "all", "shared" or "p:<id>" (saved state needs plain types); the route picks where it starts. */
    private val personKey = savedStateHandle.getStateFlow(
        KEY_PERSON,
        encode(PersonFilter.of(route.personId, route.sharedOnly)),
    )

    private data class Lookups(
        val categories: List<Category>,
        val covers: Map<Long, Attachment>,
        val people: List<Person>,
        val personFilter: PersonFilter,
        val cards: Map<Long, Card>,
    )

    private val lookups: Flow<Lookups> = combine(
        categoryRepository.observeAll(),
        documentRepository.observeCoverAttachments(),
        personRepository.observeAll(),
        personKey,
        cardRepository.observeAll(),
    ) { categories, covers, people, key, cards -> Lookups(categories, covers, people, decode(key).validIn(people), cards) }

    private val source = when {
        route.categoryId != null -> documentRepository.observeByCategory(route.categoryId)
        route.favoritesOnly -> documentRepository.observeFavorites()
        else -> documentRepository.observeAll()
    }

    val uiState: StateFlow<DocumentListUiState> = combine(
        source,
        lookups,
        sort,
        filters,
        tab,
    ) { documents, (categories, covers, people, personFilter, cards), sortName, filterNames, tabKey ->
        val today = LocalDate.now()
        val activeSort = DocumentSort.entries.firstOrNull { it.name == sortName } ?: DocumentSort.RECENTLY_ADDED
        val activeFilters = filterNames.mapNotNullTo(mutableSetOf()) { name ->
            DocumentFilter.entries.firstOrNull { it.name == name }
        }
        val categoriesById = categories.associateBy { it.id }
        val forPerson = documents.filter { personFilter.matches(it.personId) }
        val filtered = forPerson.filter { it.matches(activeFilters, today) }
        val showTabs = route.categoryId == null
        // A deleted category falls back to All.
        val tabId = tabKey.takeIf { showTabs && it != ALL_TAB && it in categoriesById }
        val counts = filtered.groupingBy { it.categoryId }.eachCount()
        val tabs = if (showTabs) {
            categories
                .filter { (counts[it.id] ?: 0) > 0 || it.id == tabId }
                .map { CategoryTab(it, counts[it.id] ?: 0) }
        } else {
            emptyList()
        }
        val visible = filtered
            .filter { tabId == null || it.categoryId == tabId }
            .sortedWith(activeSort.comparator())
        DocumentListUiState(
            isLoading = false,
            categoryId = route.categoryId,
            favoritesOnly = route.favoritesOnly,
            categoryName = route.categoryId?.let { categoriesById[it]?.name },
            sort = activeSort,
            filters = activeFilters,
            documents = visible,
            groups = if (activeSort == DocumentSort.EXPIRY_DATE) {
                groupByExpiry(visible, today)
            } else {
                listOf(DocumentGroup(header = null, documents = visible))
            },
            unfilteredCount = documents.size,
            categoriesById = categoriesById,
            covers = covers,
            cards = cards,
            today = today,
            people = people,
            personFilter = personFilter,
            showTabs = showTabs,
            tabs = tabs,
            selectedTabId = tabId,
            allCount = filtered.size,
            totalCount = forPerson.size,
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        DocumentListUiState(
            categoryId = route.categoryId,
            favoritesOnly = route.favoritesOnly,
            personFilter = PersonFilter.of(route.personId, route.sharedOnly),
            showTabs = route.categoryId == null,
        ),
    )

    /** Picks a category tab; null = All. */
    fun setTab(categoryId: Long?) {
        savedStateHandle[KEY_TAB] = categoryId ?: ALL_TAB
    }

    fun clearFilters() {
        savedStateHandle[KEY_FILTERS] = arrayListOf<String>()
    }

    fun setPersonFilter(filter: PersonFilter) {
        savedStateHandle[KEY_PERSON] = encode(filter)
    }

    fun setSort(sort: DocumentSort) {
        savedStateHandle[KEY_SORT] = sort.name
    }

    fun toggleFilter(filter: DocumentFilter) {
        val current = filters.value
        savedStateHandle[KEY_FILTERS] = ArrayList(if (filter.name in current) current - filter.name else current + filter.name)
    }

    private fun Document.matches(filters: Set<DocumentFilter>, today: LocalDate): Boolean = filters.all { filter ->
        when (filter) {
            DocumentFilter.HAS_EXPIRY -> expiryDate != null
            DocumentFilter.EXPIRED -> expiryDate?.isBefore(today) == true
            DocumentFilter.FAVORITES -> isFavorite
        }
    }

    private fun DocumentSort.comparator(): Comparator<Document> = when (this) {
        DocumentSort.RECENTLY_ADDED -> compareByDescending<Document> { it.createdAt }.thenByDescending { it.id }
        DocumentSort.TITLE -> compareBy(String.CASE_INSENSITIVE_ORDER) { it: Document -> it.title }
        // Soonest first; documents without a date go last.
        DocumentSort.EXPIRY_DATE -> compareBy<Document, LocalDate?>(nullsLast()) { it.expiryDate }
            .thenBy(String.CASE_INSENSITIVE_ORDER) { it.title }
    }

    companion object {
        private const val KEY_SORT = "list_sort"
        private const val KEY_FILTERS = "list_filters"
        private const val KEY_PERSON = "list_person"
        private const val KEY_TAB = "list_tab"
        private const val ALL_TAB = -1L
        private const val PERSON_PREFIX = "p:"

        private fun encode(filter: PersonFilter): String = when (filter) {
            PersonFilter.Everyone -> "all"
            PersonFilter.Shared -> "shared"
            is PersonFilter.Of -> PERSON_PREFIX + filter.personId
        }

        private fun decode(key: String): PersonFilter = when {
            key == "shared" -> PersonFilter.Shared
            key.startsWith(PERSON_PREFIX) -> key.removePrefix(PERSON_PREFIX).toLongOrNull()?.let { PersonFilter.Of(it) }
                ?: PersonFilter.Everyone
            else -> PersonFilter.Everyone
        }

        /**
         * Splits an expiry-sorted list into Expired · This week · This month · Later · No expiry date.
         * The order inside each group is kept; empty groups are left out.
         */
        internal fun groupByExpiry(
            sorted: List<Document>,
            today: LocalDate,
            locale: Locale = Locale.getDefault(),
        ): List<DocumentGroup> {
            val weekEnd = CalendarPeriods.endOfWeek(today, locale)
            val monthEnd = CalendarPeriods.endOfMonth(today)
            return sorted
                .groupBy { document ->
                    val date = document.expiryDate
                    when {
                        date == null -> ExpiryGroup.NO_DATE
                        date < today -> ExpiryGroup.EXPIRED
                        date <= weekEnd -> ExpiryGroup.THIS_WEEK
                        date <= monthEnd -> ExpiryGroup.THIS_MONTH
                        else -> ExpiryGroup.LATER
                    }
                }
                .map { (group, list) -> DocumentGroup(group, list) }
                .sortedBy { it.header?.ordinal }
        }
    }
}
