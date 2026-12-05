package com.docvault.feature.home.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.docvault.feature.categories.domain.Category
import com.docvault.feature.categories.domain.CategoryRepository
import com.docvault.feature.documents.domain.Attachment
import com.docvault.feature.documents.domain.Document
import com.docvault.feature.documents.domain.DocumentRepository
import com.docvault.feature.documents.domain.ExpiryStatus
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate
import javax.inject.Inject

data class HomeUiState(
    val isLoading: Boolean = true,
    val today: LocalDate = LocalDate.now(),
    /** Already expired or expiring within [ExpiryStatus.SOON_DAYS] days, soonest first. */
    val expiringSoon: List<Document> = emptyList(),
    val categories: List<Category> = emptyList(),
    val recent: List<Document> = emptyList(),
    val favorites: List<Document> = emptyList(),
    /** First attachment per document id, for thumbnails. */
    val covers: Map<Long, Attachment> = emptyMap(),
    val documentCount: Int = 0,
) {
    val categoriesById: Map<Long, Category> = categories.associateBy { it.id }

    /** Documents whose expiry / due date has passed (summary header). */
    val expiredCount: Int = expiringSoon.count { it.expiryDate?.isBefore(today) == true }

    /** Documents expiring today or within the next [ExpiryStatus.SOON_DAYS] days (summary header). */
    val expiringCount: Int = expiringSoon.size - expiredCount
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class HomeViewModel @Inject constructor(
    categoryRepository: CategoryRepository,
    documentRepository: DocumentRepository,
) : ViewModel() {

    /**
     * "Today" is read each time the screen starts collecting, so the list is right after
     * midnight once the app comes back to the foreground.
     */
    private val expiring: Flow<Pair<LocalDate, List<Document>>> =
        flow { emit(LocalDate.now()) }.flatMapLatest { today ->
            documentRepository
                .observeExpiringBetween(LocalDate.MIN, today.plusDays(ExpiryStatus.SOON_DAYS))
                .map { today to it }
        }

    private val lists: Flow<Triple<List<Document>, List<Document>, Map<Long, Attachment>>> = combine(
        documentRepository.observeRecent(RECENT_LIMIT),
        documentRepository.observeFavorites(),
        documentRepository.observeCoverAttachments(),
    ) { recent, favorites, covers -> Triple(recent, favorites, covers) }

    val uiState: StateFlow<HomeUiState> = combine(
        expiring,
        categoryRepository.observeAll(),
        lists,
        documentRepository.observeCount(),
    ) { (today, expiringSoon), categories, (recent, favorites, covers), count ->
        HomeUiState(
            isLoading = false,
            today = today,
            expiringSoon = expiringSoon,
            categories = categories,
            recent = recent,
            favorites = favorites,
            covers = covers,
            documentCount = count,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState())

    private companion object {
        const val RECENT_LIMIT = 10
    }
}
