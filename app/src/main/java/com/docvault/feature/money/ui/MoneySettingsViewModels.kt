package com.docvault.feature.money.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.docvault.feature.categories.ui.CategoryColors
import com.docvault.feature.money.domain.AccountNameTakenException
import com.docvault.feature.money.domain.AccountType
import com.docvault.feature.money.domain.CommitmentRepository
import com.docvault.feature.money.domain.LoanRepository
import com.docvault.feature.money.domain.MoneyAccount
import com.docvault.feature.money.domain.MoneyCategory
import com.docvault.feature.money.domain.MoneyCategoryNameTakenException
import com.docvault.feature.money.domain.MoneyKind
import com.docvault.feature.money.domain.MoneyRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

// --- Paid with (D139) ---

data class MoneyAccountsUiState(
    val isLoading: Boolean = true,
    /** Labels in use first (in their order), archived ones last. */
    val accounts: List<MoneyAccount> = emptyList(),
    val draft: AccountDraft? = null,
    val pendingDelete: MoneyAccount? = null,
    /** Bills and loans paid with [pendingDelete]. */
    val pendingDeleteBills: Int = 0,
    val pendingDeleteLoans: Int = 0,
)

/** Settings → Money → Paid with: add, rename, reorder, archive and delete labels. */
@HiltViewModel
class MoneyAccountsViewModel @Inject constructor(
    private val moneyRepository: MoneyRepository,
    commitmentRepository: CommitmentRepository,
    loanRepository: LoanRepository,
) : ViewModel() {

    private val draft = MutableStateFlow<AccountDraft?>(null)
    private val pendingDelete = MutableStateFlow<MoneyAccount?>(null)

    val uiState: StateFlow<MoneyAccountsUiState> = combine(
        moneyRepository.observeAccounts(),
        commitmentRepository.observeCommitments(),
        loanRepository.observeLoans(),
        draft,
        pendingDelete,
    ) { accounts, bills, loans, draft, pending ->
        MoneyAccountsUiState(
            isLoading = false,
            accounts = accounts,
            draft = draft,
            pendingDelete = pending,
            pendingDeleteBills = if (pending == null) 0 else bills.count { it.accountId == pending.id },
            pendingDeleteLoans = if (pending == null) 0 else loans.count { it.loan.accountId == pending.id },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MoneyAccountsUiState())

    fun startAdd() {
        draft.value = AccountDraft()
    }

    fun startEdit(account: MoneyAccount) {
        draft.value = AccountDraft(id = account.id, name = account.name, type = account.type)
    }

    fun updateDraft(transform: (AccountDraft) -> AccountDraft) = draft.update { it?.let(transform)?.copy(error = null) }

    fun dismissDraft() {
        draft.value = null
    }

    fun saveDraft() {
        val current = draft.value ?: return
        val name = current.name.trim()
        if (name.isEmpty()) {
            draft.value = current.copy(error = AccountDraftError.NAME_BLANK)
            return
        }
        viewModelScope.launch {
            try {
                if (current.isNew) {
                    moneyRepository.addAccount(name, current.type)
                } else {
                    val stored = uiState.value.accounts.firstOrNull { it.id == current.id } ?: return@launch
                    moneyRepository.updateAccount(stored.copy(name = name, type = if (stored.type == AccountType.CARD) stored.type else current.type))
                }
                draft.value = null
            } catch (_: AccountNameTakenException) {
                draft.value = current.copy(error = AccountDraftError.NAME_TAKEN)
            }
        }
    }

    /** Moves a label one place up (-1) or down (+1) among the labels in use. */
    fun move(account: MoneyAccount, offset: Int) {
        val active = uiState.value.accounts.filter { !it.isArchived }.map { it.id }.toMutableList()
        val from = active.indexOf(account.id)
        val to = from + offset
        if (from < 0 || to !in active.indices) return
        active.add(to, active.removeAt(from))
        viewModelScope.launch { moneyRepository.reorderAccounts(active) }
    }

    fun setArchived(account: MoneyAccount, archived: Boolean) {
        viewModelScope.launch { moneyRepository.setAccountArchived(account.id, archived) }
    }

    fun requestDelete(account: MoneyAccount) {
        pendingDelete.value = account
    }

    fun dismissDelete() {
        pendingDelete.value = null
    }

    /** Its transactions stay, with no "Paid with" set. */
    fun confirmDelete() {
        val account = pendingDelete.value ?: return
        pendingDelete.value = null
        viewModelScope.launch { moneyRepository.deleteAccount(account.id) }
    }
}

// --- Categories ---

/** A money category being added ([id] 0) or edited. */
data class MoneyCategoryDraft(
    val id: Long = 0,
    val kind: MoneyKind,
    val name: String = "",
    val iconKey: String = MoneyIcons.FALLBACK_KEY,
    val colorHex: String = CategoryColors.palette.first(),
    val error: MoneyCategoryDraftError? = null,
) {
    val isNew: Boolean get() = id == 0L
}

enum class MoneyCategoryDraftError { NAME_BLANK, NAME_TAKEN }

data class MoneyCategoriesUiState(
    val isLoading: Boolean = true,
    val kind: MoneyKind = MoneyKind.EXPENSE,
    /** The categories of [kind], in their order. */
    val categories: List<MoneyCategory> = emptyList(),
    val draft: MoneyCategoryDraft? = null,
    val pendingDelete: MoneyCategory? = null,
    /** Bills in [pendingDelete]. */
    val pendingDeleteBills: Int = 0,
)

/** Settings → Money → Categories: add, rename, recolor, reorder; system ones can't be deleted. */
@HiltViewModel
class MoneyCategoriesViewModel @Inject constructor(
    private val moneyRepository: MoneyRepository,
    commitmentRepository: CommitmentRepository,
) : ViewModel() {

    private val kind = MutableStateFlow(MoneyKind.EXPENSE)
    private val draft = MutableStateFlow<MoneyCategoryDraft?>(null)
    private val pendingDelete = MutableStateFlow<MoneyCategory?>(null)

    val uiState: StateFlow<MoneyCategoriesUiState> = combine(
        moneyRepository.observeCategories(),
        commitmentRepository.observeCommitments(),
        kind,
        draft,
        pendingDelete,
    ) { categories, bills, kind, draft, pending ->
        MoneyCategoriesUiState(
            isLoading = false,
            kind = kind,
            categories = categories.filter { it.kind == kind },
            draft = draft,
            pendingDelete = pending,
            pendingDeleteBills = if (pending == null) 0 else bills.count { it.categoryId == pending.id },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MoneyCategoriesUiState())

    fun setKind(value: MoneyKind) {
        kind.value = value
    }

    fun startAdd() {
        val used = uiState.value.categories.map { it.colorHex.uppercase() }.toSet()
        val color = CategoryColors.palette.firstOrNull { it.uppercase() !in used } ?: CategoryColors.palette.first()
        draft.value = MoneyCategoryDraft(kind = kind.value, colorHex = color)
    }

    fun startEdit(category: MoneyCategory) {
        draft.value = MoneyCategoryDraft(category.id, category.kind, category.name, category.iconKey, category.colorHex)
    }

    fun updateDraft(transform: (MoneyCategoryDraft) -> MoneyCategoryDraft) = draft.update { it?.let(transform)?.copy(error = null) }

    fun dismissDraft() {
        draft.value = null
    }

    fun saveDraft() {
        val current = draft.value ?: return
        val name = current.name.trim()
        if (name.isEmpty()) {
            draft.value = current.copy(error = MoneyCategoryDraftError.NAME_BLANK)
            return
        }
        viewModelScope.launch {
            try {
                if (current.isNew) {
                    moneyRepository.addCategory(current.kind, name, current.iconKey, current.colorHex)
                } else {
                    val stored = uiState.value.categories.firstOrNull { it.id == current.id } ?: return@launch
                    moneyRepository.updateCategory(stored.copy(name = name, iconKey = current.iconKey, colorHex = current.colorHex))
                }
                draft.value = null
            } catch (_: MoneyCategoryNameTakenException) {
                draft.value = current.copy(error = MoneyCategoryDraftError.NAME_TAKEN)
            }
        }
    }

    fun move(category: MoneyCategory, offset: Int) {
        val ids = uiState.value.categories.map { it.id }.toMutableList()
        val from = ids.indexOf(category.id)
        val to = from + offset
        if (from < 0 || to !in ids.indices) return
        ids.add(to, ids.removeAt(from))
        viewModelScope.launch { moneyRepository.reorderCategories(ids) }
    }

    fun requestDelete(category: MoneyCategory) {
        if (!category.isSystem) pendingDelete.value = category
    }

    fun dismissDelete() {
        pendingDelete.value = null
    }

    /** Its transactions stay, with no category. */
    fun confirmDelete() {
        val category = pendingDelete.value ?: return
        pendingDelete.value = null
        viewModelScope.launch { moneyRepository.deleteCategory(category.id) }
    }
}
