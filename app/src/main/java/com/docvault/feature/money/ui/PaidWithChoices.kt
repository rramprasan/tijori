package com.docvault.feature.money.ui

import com.docvault.feature.cards.domain.CardRepository
import com.docvault.feature.documents.domain.DocumentRepository
import com.docvault.feature.money.domain.AccountNameTakenException
import com.docvault.feature.money.domain.AccountType
import com.docvault.feature.money.domain.MoneyAccount
import com.docvault.feature.money.domain.MoneyRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import javax.inject.Inject

/**
 * A "Paid with" choice: a label, or a saved card that has none yet (it gets one when picked,
 * `MoneyRepository.accountForCard`).
 */
data class PaidWithOption(
    val accountId: Long?,
    val cardDocumentId: Long?,
    val name: String,
    val type: AccountType,
)

/** A "Paid with" label being added or renamed ([id] 0 = new). */
data class AccountDraft(
    val id: Long = 0,
    val name: String = "",
    val type: AccountType = AccountType.BANK,
    val error: AccountDraftError? = null,
    /** Quick add: the new label fills the transfer's "to" side instead of "Paid with". */
    val forTransferTo: Boolean = false,
) {
    val isNew: Boolean get() = id == 0L
    val isCard: Boolean get() = type == AccountType.CARD
}

enum class AccountDraftError { NAME_BLANK, NAME_TAKEN }

/** The "Paid with" labels and saved cards that quick add and a bill's form offer. */
class PaidWithChoices @Inject constructor(
    private val moneyRepository: MoneyRepository,
    cardRepository: CardRepository,
    documentRepository: DocumentRepository,
) {
    data class Choices(
        val accounts: List<MoneyAccount>,
        /** Saved cards by document id with their titles. */
        val cards: List<Pair<Long, String>>,
    ) {
        /**
         * Labels that can be picked, plus the [chosen] ones (archived / deleted-card ones stay visible
         * on an old transaction), then cards without a label.
         */
        fun options(chosen: Set<Long>): List<PaidWithOption> {
            val labels = accounts.filter { it.isPickable || it.id in chosen }
                .map { PaidWithOption(it.id, it.cardDocumentId, it.name, it.type) }
            val labelled = accounts.mapNotNullTo(HashSet()) { it.cardDocumentId }
            val unlabelled = cards.filter { (id, _) -> id !in labelled }
                .map { (id, title) -> PaidWithOption(accountId = null, cardDocumentId = id, name = title, type = AccountType.CARD) }
            return labels + unlabelled
        }
    }

    val choices: Flow<Choices> = combine(
        moneyRepository.observeAccounts(),
        cardRepository.observeAll(),
        documentRepository.observeAll(),
    ) { accounts, cards, documents ->
        Choices(accounts, documents.filter { it.id in cards }.map { it.id to it.title })
    }

    /** The label's id; a saved card gets its label first. */
    suspend fun accountId(option: PaidWithOption): Long? =
        option.accountId ?: option.cardDocumentId?.let { moneyRepository.accountForCard(it) }

    /** observeAccounts lists archived labels last; the first pickable one is Cash on a fresh install. */
    suspend fun firstPickable(): Long? = moneyRepository.observeAccounts().first().firstOrNull { it.isPickable }?.id

    /** Adds the label in [draft] and hands its id to [onAdded]; returns what is wrong with it, or null. */
    suspend fun add(draft: AccountDraft, onAdded: (Long) -> Unit): AccountDraftError? {
        val name = draft.name.trim()
        if (name.isEmpty()) return AccountDraftError.NAME_BLANK
        return try {
            onAdded(moneyRepository.addAccount(name, draft.type))
            null
        } catch (_: AccountNameTakenException) {
            AccountDraftError.NAME_TAKEN
        }
    }
}
