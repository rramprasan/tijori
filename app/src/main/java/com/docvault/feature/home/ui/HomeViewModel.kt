package com.docvault.feature.home.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.docvault.feature.cards.domain.Card
import com.docvault.feature.cards.domain.CardRepository
import com.docvault.feature.categories.domain.Category
import com.docvault.feature.categories.domain.CategoryRepository
import com.docvault.feature.documents.domain.Attachment
import com.docvault.feature.documents.domain.Document
import com.docvault.feature.documents.domain.DocumentRepository
import com.docvault.feature.documents.domain.ExpiryStatus
import com.docvault.feature.people.domain.Person
import com.docvault.feature.people.domain.PersonFilter
import com.docvault.feature.people.domain.PersonRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate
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
) {
    val categoriesById: Map<Long, Category> = categories.associateBy { it.id }
    val peopleById: Map<Long, Person> = people.associateBy { it.id }

    /** Documents whose expiry / due date has passed (summary header). */
    val expiredCount: Int = expiringSoon.count { it.expiryDate?.isBefore(today) == true }

    /** Documents expiring today or within the next [ExpiryStatus.SOON_DAYS] days (summary header). */
    val expiringCount: Int = expiringSoon.size - expiredCount
}

@HiltViewModel
class HomeViewModel @Inject constructor(
    categoryRepository: CategoryRepository,
    documentRepository: DocumentRepository,
    personRepository: PersonRepository,
    cardRepository: CardRepository,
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

    /**
     * Everything is worked out from all documents (newest change first) in memory, so one person
     * filter applies to the stats, each list and the category counts alike. "Today" is read on
     * every change, so the lists are right after midnight.
     */
    val uiState: StateFlow<HomeUiState> = combine(
        documentRepository.observeAll(),
        lookups,
        personFilter,
    ) { all, (categories, covers, people, cards), requested ->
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
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState())

    fun setPersonFilter(filter: PersonFilter) {
        personFilter.value = filter
    }

    private companion object {
        const val RECENT_LIMIT = 10
    }
}
