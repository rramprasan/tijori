package com.docvault.feature.search.ui

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.docvault.feature.categories.domain.Category
import com.docvault.feature.categories.domain.CategoryRepository
import com.docvault.feature.documents.domain.Attachment
import com.docvault.feature.documents.domain.Document
import com.docvault.feature.documents.domain.DocumentRepository
import com.docvault.feature.people.domain.Person
import com.docvault.feature.people.domain.PersonRepository
import com.docvault.feature.search.domain.RecentSearchesRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

data class SearchUiState(
    val query: String = "",
    /** null while the query is blank (show recent searches instead). */
    val results: List<Document>? = null,
    val recentSearches: List<String> = emptyList(),
    val categoriesById: Map<Long, Category> = emptyMap(),
    val covers: Map<Long, Attachment> = emptyMap(),
    /** Document id → the text of a file whose words matched (section 12), for the result's excerpt. */
    val fileTexts: Map<Long, String> = emptyMap(),
    val today: LocalDate = LocalDate.now(),
    /** Family members by id (section 14): results show whose document it is. */
    val peopleById: Map<Long, Person> = emptyMap(),
)

/** Live full-text search (debounced 300 ms) plus recent searches. */
@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
@HiltViewModel
class SearchViewModel @Inject constructor(
    private val savedStateHandle: SavedStateHandle,
    categoryRepository: CategoryRepository,
    documentRepository: DocumentRepository,
    private val recentSearchesRepository: RecentSearchesRepository,
    personRepository: PersonRepository,
) : ViewModel() {

    private val query: StateFlow<String> = savedStateHandle.getStateFlow(KEY_QUERY, "")

    private val debouncedQuery: Flow<String> = query
        .map { it.trim() }
        .debounce { if (it.isEmpty()) 0L else DEBOUNCE_MS }
        .distinctUntilChanged()

    private val results: Flow<Pair<List<Document>, Map<Long, String>>?> = debouncedQuery
        .flatMapLatest { text ->
            if (text.isEmpty()) {
                flowOf(null)
            } else {
                combine(documentRepository.search(text), documentRepository.searchFileText(text)) { found, texts -> found to texts }
            }
        }

    private data class Lookups(
        val categoriesById: Map<Long, Category>,
        val covers: Map<Long, Attachment>,
        val peopleById: Map<Long, Person>,
    )

    private val lookups: Flow<Lookups> = combine(
        categoryRepository.observeAll(),
        documentRepository.observeCoverAttachments(),
        personRepository.observeAll(),
    ) { categories, covers, people -> Lookups(categories.associateBy { it.id }, covers, people.associateBy { it.id }) }

    val uiState: StateFlow<SearchUiState> = combine(
        query,
        results,
        recentSearchesRepository.recent,
        lookups,
    ) { text, found, recent, (categoriesById, covers, peopleById) ->
        SearchUiState(
            query = text,
            results = if (text.isBlank()) null else found?.first,
            fileTexts = if (text.isBlank()) emptyMap() else found?.second.orEmpty(),
            recentSearches = recent,
            categoriesById = categoriesById,
            covers = covers,
            peopleById = peopleById,
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        SearchUiState(query = savedStateHandle[KEY_QUERY] ?: ""),
    )

    fun onQueryChange(text: String) {
        savedStateHandle[KEY_QUERY] = text
    }

    /** Remembers the current query (keyboard "Search" or opening a result). */
    fun rememberQuery() {
        val text = query.value.trim()
        if (text.isEmpty()) return
        viewModelScope.launch { recentSearchesRepository.add(text) }
    }

    fun removeRecent(text: String) {
        viewModelScope.launch { recentSearchesRepository.remove(text) }
    }

    fun clearRecent() {
        viewModelScope.launch { recentSearchesRepository.clear() }
    }

    private companion object {
        const val KEY_QUERY = "search_query"
        const val DEBOUNCE_MS = 300L
    }
}
