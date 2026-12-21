package com.docvault.feature.money.domain

import com.docvault.feature.people.domain.PersonFilter
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate
import java.time.YearMonth

/** Money (section 17 part A): "Paid with" labels, categories and transactions. */
interface MoneyRepository {

    // --- Paid with (D139) ---

    /** Every label, archived ones last, each with its [MoneyAccount.transactionCount]. */
    fun observeAccounts(): Flow<List<MoneyAccount>>

    suspend fun getAccount(id: Long): MoneyAccount?

    /**
     * Adds a label at the end and returns its id. Card labels come from [accountForCard] instead.
     * @throws AccountNameTakenException if the name is already used.
     */
    suspend fun addAccount(name: String, type: AccountType): Long

    /**
     * Renames a label or changes its type (not to or from [AccountType.CARD]).
     * @throws AccountNameTakenException if the new name is already used.
     */
    suspend fun updateAccount(account: MoneyAccount)

    /** Archived labels are hidden from pickers and stay on old transactions. */
    suspend fun setAccountArchived(id: Long, archived: Boolean)

    /** Deletes a label; its transactions stay, with no "Paid with" set. */
    suspend fun deleteAccount(id: Long)

    suspend fun reorderAccounts(orderedIds: List<Long>)

    /**
     * The label for a saved card, made the first time the card is picked: the card's title, or
     * "title ··1234" when that name is taken. Null if [cardDocumentId] isn't a card.
     */
    suspend fun accountForCard(cardDocumentId: Long): Long?

    // --- Categories ---

    /** Every money category, expense ones first, each with its [MoneyCategory.transactionCount]. */
    fun observeCategories(): Flow<List<MoneyCategory>>

    /** @throws MoneyCategoryNameTakenException if [kind] already has a category with this name. */
    suspend fun addCategory(kind: MoneyKind, name: String, iconKey: String, colorHex: String): Long

    /** Renames, recolors or changes the icon. @throws MoneyCategoryNameTakenException */
    suspend fun updateCategory(category: MoneyCategory)

    /** Deletes a category the user added; its transactions stay, with no category. False for a system one. */
    suspend fun deleteCategory(id: Long): Boolean

    /** The categories in [orderedIds] (one kind) get sortOrder 0, 1, 2, ... */
    suspend fun reorderCategories(orderedIds: List<Long>)

    /** The categories of [kind] used most in the last 90 days, most used first (quick add chips). */
    suspend fun mostUsedCategoryIds(kind: TransactionKind, limit: Int = 8, today: LocalDate = LocalDate.now()): List<Long>

    // --- Transactions ---

    fun observeTransactions(filter: TransactionFilter): Flow<List<MoneyTransaction>>

    fun observeTransaction(id: Long): Flow<MoneyTransaction?>

    suspend fun getTransaction(id: Long): MoneyTransaction?

    /**
     * Adds ([MoneyTransaction.id] 0) or updates a transaction and returns its id. Names are
     * ignored. A transfer keeps no category; income and expense keep no "to" label. An update
     * keeps the stored [MoneyTransaction.commitmentId] and [MoneyTransaction.dueDate]. When it
     * changes the amount of an EMI, the interest stays and the rest is principal.
     * @throws IllegalArgumentException for an amount ≤ 0, an unknown currency, a transfer
     *   without two different labels, a category of the other kind, a commitment without its due
     *   date, or a principal and interest that don't add up to the amount.
     */
    suspend fun saveTransaction(transaction: MoneyTransaction): Long

    /** Deletes a transaction and returns it, for Undo ([restoreTransaction]). */
    suspend fun deleteTransaction(id: Long): MoneyTransaction?

    /** Puts back a transaction from [deleteTransaction] with its id; links to rows gone since are dropped. */
    suspend fun restoreTransaction(transaction: MoneyTransaction)

    /** The label last used for [kind], for quick add's default. */
    suspend fun lastUsedAccountId(kind: TransactionKind): Long?

    /** The payments linked to a document, newest first (names are not filled). */
    fun observeByDocument(documentId: Long): Flow<List<MoneyTransaction>>

    // --- Currency (D158) ---

    /** How many entries, bills (D166), loans, card statements, budgets and debts are in [currencyCode]. */
    suspend fun countInCurrency(currencyCode: String): Int

    /** Relabels every entry, bill, loan, card statement, budget and debt in [from] as [to]: ₹500 becomes $500, nothing is converted. */
    suspend fun relabelCurrency(from: String, to: String)

    // --- Summaries (only entries in [currencyCode] add up, D158) ---

    fun observeTotals(month: YearMonth, currencyCode: String, person: PersonFilter = PersonFilter.Everyone): Flow<MoneyTotals>

    /** Totals per category of [kind] (income or expense) in [month], largest first. */
    fun observeCategoryTotals(
        month: YearMonth,
        currencyCode: String,
        kind: TransactionKind = TransactionKind.EXPENSE,
        person: PersonFilter = PersonFilter.Everyone,
    ): Flow<List<CategoryTotal>>
}
