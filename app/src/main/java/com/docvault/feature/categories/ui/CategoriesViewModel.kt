package com.docvault.feature.categories.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.docvault.feature.categories.domain.Category
import com.docvault.feature.categories.domain.CategoryNameTakenException
import com.docvault.feature.categories.domain.CategoryRepository
import com.docvault.feature.categories.domain.DefaultCategoryDeletionException
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** A category being added ([id] == 0) or edited in the dialog. */
data class CategoryDraft(
    val id: Long = 0,
    val name: String = "",
    val iconKey: String = CategoryIcons.FALLBACK_KEY,
    val colorHex: String = CategoryColors.palette.first(),
    val error: CategoryDraftError? = null,
) {
    val isNew: Boolean get() = id == 0L
}

enum class CategoryDraftError { NAME_BLANK, NAME_TAKEN }

data class CategoriesUiState(
    val isLoading: Boolean = true,
    val categories: List<Category> = emptyList(),
    val draft: CategoryDraft? = null,
    val pendingDelete: Category? = null,
    /** A category that can't be deleted: documents in it have loan details (section 17). */
    val cannotDelete: Category? = null,
)

@HiltViewModel
class CategoriesViewModel @Inject constructor(
    private val categoryRepository: CategoryRepository,
) : ViewModel() {

    private val draft = MutableStateFlow<CategoryDraft?>(null)
    private val pendingDelete = MutableStateFlow<Category?>(null)
    private val cannotDelete = MutableStateFlow<Category?>(null)

    val uiState: StateFlow<CategoriesUiState> = combine(
        categoryRepository.observeAll(),
        draft,
        pendingDelete,
        cannotDelete,
    ) { categories, draft, pendingDelete, cannotDelete ->
        CategoriesUiState(isLoading = false, categories = categories, draft = draft, pendingDelete = pendingDelete, cannotDelete = cannotDelete)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CategoriesUiState())

    fun startAdd() {
        val used = uiState.value.categories.map { it.colorHex }.toSet()
        draft.value = CategoryDraft(colorHex = CategoryColors.palette.firstOrNull { it !in used } ?: CategoryColors.palette.first())
    }

    fun startEdit(category: Category) {
        draft.value = CategoryDraft(category.id, category.name, category.iconKey, category.colorHex)
    }

    fun updateDraft(transform: (CategoryDraft) -> CategoryDraft) {
        draft.update { current -> current?.let(transform)?.copy(error = null) }
    }

    fun dismissDraft() {
        draft.value = null
    }

    fun saveDraft() {
        val current = draft.value ?: return
        if (current.name.isBlank()) {
            draft.value = current.copy(error = CategoryDraftError.NAME_BLANK)
            return
        }
        viewModelScope.launch {
            try {
                if (current.isNew) {
                    categoryRepository.add(current.name, current.iconKey, current.colorHex)
                } else {
                    val stored = uiState.value.categories.firstOrNull { it.id == current.id } ?: return@launch
                    categoryRepository.update(
                        stored.copy(name = current.name, iconKey = current.iconKey, colorHex = current.colorHex),
                    )
                }
                draft.value = null
            } catch (_: CategoryNameTakenException) {
                draft.value = current.copy(error = CategoryDraftError.NAME_TAKEN)
            }
        }
    }

    /** Moves [category] one place up (-1) or down (+1) and saves the new order. */
    fun move(category: Category, offset: Int) {
        val ids = uiState.value.categories.map { it.id }.toMutableList()
        val from = ids.indexOf(category.id)
        val to = from + offset
        if (from < 0 || to !in ids.indices) return
        ids.add(to, ids.removeAt(from))
        viewModelScope.launch { categoryRepository.reorder(ids) }
    }

    fun requestDelete(category: Category) {
        if (!category.isDefault) pendingDelete.value = category
    }

    fun dismissDelete() {
        pendingDelete.value = null
    }

    fun confirmDelete() {
        val category = pendingDelete.value ?: return
        pendingDelete.value = null
        viewModelScope.launch {
            try {
                categoryRepository.delete(category)
            } catch (_: DefaultCategoryDeletionException) {
                // Never offered for default categories: this one holds loans.
                cannotDelete.value = category
            }
        }
    }

    fun dismissCannotDelete() {
        cannotDelete.value = null
    }
}
