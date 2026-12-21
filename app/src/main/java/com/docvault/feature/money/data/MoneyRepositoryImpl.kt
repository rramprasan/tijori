package com.docvault.feature.money.data

import androidx.room.withTransaction
import com.docvault.core.database.AppDatabase
import com.docvault.core.util.Money
import com.docvault.feature.cards.data.CardDao
import com.docvault.feature.documents.data.DocumentDao
import com.docvault.feature.money.domain.AccountNameTakenException
import com.docvault.feature.money.domain.AccountType
import com.docvault.feature.money.domain.CategoryTotal
import com.docvault.feature.money.domain.MoneyAccount
import com.docvault.feature.money.domain.MoneyCategory
import com.docvault.feature.money.domain.MoneyCategoryNameTakenException
import com.docvault.feature.money.domain.MoneyKind
import com.docvault.feature.money.domain.MoneyRepository
import com.docvault.feature.money.domain.MoneyTotals
import com.docvault.feature.money.domain.MoneyTransaction
import com.docvault.feature.money.domain.TransactionFilter
import com.docvault.feature.money.domain.TransactionKind
import com.docvault.feature.people.data.PersonDao
import com.docvault.feature.people.domain.PersonFilter
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class MoneyRepositoryImpl @Inject constructor(
    private val database: AppDatabase,
    private val accountDao: MoneyAccountDao,
    private val categoryDao: MoneyCategoryDao,
    private val transactionDao: MoneyTransactionDao,
    private val commitmentDao: CommitmentDao,
    private val loanDao: LoanDao,
    private val cardBillDao: CardBillDao,
    private val budgetDao: BudgetDao,
    private val debtDao: DebtDao,
    private val documentDao: DocumentDao,
    private val cardDao: CardDao,
    private val personDao: PersonDao,
) : MoneyRepository {

    // --- Paid with ---

    override fun observeAccounts(): Flow<List<MoneyAccount>> =
        accountDao.observeAllWithCounts().map { rows -> rows.map { it.account.toDomain(it.transactionCount) } }

    override suspend fun getAccount(id: Long): MoneyAccount? = accountDao.getById(id)?.toDomain()

    override suspend fun addAccount(name: String, type: AccountType): Long {
        require(type != AccountType.CARD) { "Card labels are made from saved cards" }
        val cleanName = cleanName(name)
        return database.withTransaction {
            if (accountDao.isNameTaken(cleanName)) throw AccountNameTakenException(cleanName)
            accountDao.insert(
                MoneyAccountEntity(name = cleanName, type = type, sortOrder = accountDao.maxSortOrder() + 1, createdAt = Instant.now()),
            )
        }
    }

    override suspend fun updateAccount(account: MoneyAccount) {
        val cleanName = cleanName(account.name)
        database.withTransaction {
            val stored = accountDao.getById(account.id) ?: return@withTransaction
            if (accountDao.isNameTaken(cleanName, excludeId = account.id)) throw AccountNameTakenException(cleanName)
            // A card label stays a card label, and nothing else becomes one.
            val type = if (stored.type == AccountType.CARD || account.type == AccountType.CARD) stored.type else account.type
            accountDao.update(stored.copy(name = cleanName, type = type))
        }
    }

    override suspend fun setAccountArchived(id: Long, archived: Boolean) {
        val stored = accountDao.getById(id) ?: return
        accountDao.update(stored.copy(isArchived = archived))
    }

    override suspend fun deleteAccount(id: Long) = accountDao.deleteById(id)

    override suspend fun reorderAccounts(orderedIds: List<Long>) = accountDao.reorder(orderedIds)

    override suspend fun accountForCard(cardDocumentId: Long): Long? = database.withTransaction {
        accountDao.getByCard(cardDocumentId)?.let { existing ->
            if (existing.isArchived) accountDao.update(existing.copy(isArchived = false))
            return@withTransaction existing.id
        }
        val card = cardDao.getByDocument(cardDocumentId) ?: return@withTransaction null
        val title = documentDao.getById(cardDocumentId)?.title?.trim().orEmpty().ifEmpty { "··${card.last4}" }
        val name = uniqueAccountName(listOf(title, "$title ··${card.last4}"))
        accountDao.insert(
            MoneyAccountEntity(
                name = name,
                type = AccountType.CARD,
                cardDocumentId = cardDocumentId,
                sortOrder = accountDao.maxSortOrder() + 1,
                createdAt = Instant.now(),
            ),
        )
    }

    /** The first free name of [candidates], else the last one with " (2)", " (3)" ... */
    private suspend fun uniqueAccountName(candidates: List<String>): String {
        candidates.firstOrNull { !accountDao.isNameTaken(it) }?.let { return it }
        val base = candidates.last()
        var n = 2
        while (accountDao.isNameTaken("$base ($n)")) n++
        return "$base ($n)"
    }

    // --- Categories ---

    override fun observeCategories(): Flow<List<MoneyCategory>> =
        categoryDao.observeAllWithCounts().map { rows -> rows.map { it.category.toDomain(it.transactionCount) } }

    override suspend fun addCategory(kind: MoneyKind, name: String, iconKey: String, colorHex: String): Long {
        val cleanName = cleanName(name)
        return database.withTransaction {
            if (categoryDao.isNameTaken(kind, cleanName)) throw MoneyCategoryNameTakenException(cleanName)
            categoryDao.insert(
                MoneyCategoryEntity(
                    kind = kind,
                    name = cleanName,
                    iconKey = iconKey,
                    colorHex = colorHex,
                    sortOrder = categoryDao.maxSortOrder(kind) + 1,
                ),
            )
        }
    }

    override suspend fun updateCategory(category: MoneyCategory) {
        val cleanName = cleanName(category.name)
        database.withTransaction {
            val stored = categoryDao.getById(category.id) ?: return@withTransaction
            if (categoryDao.isNameTaken(stored.kind, cleanName, excludeId = stored.id)) throw MoneyCategoryNameTakenException(cleanName)
            // The kind never changes: its transactions would end up with a category of the other kind.
            categoryDao.update(stored.copy(name = cleanName, iconKey = category.iconKey, colorHex = category.colorHex))
        }
    }

    override suspend fun deleteCategory(id: Long): Boolean = categoryDao.deleteCustomById(id) > 0

    override suspend fun reorderCategories(orderedIds: List<Long>) = categoryDao.reorder(orderedIds)

    override suspend fun mostUsedCategoryIds(kind: TransactionKind, limit: Int, today: LocalDate): List<Long> =
        transactionDao.mostUsedCategoryIds(kind, today.minusDays(RECENT_DAYS), limit)

    // --- Transactions ---

    override fun observeTransactions(filter: TransactionFilter): Flow<List<MoneyTransaction>> {
        val (personMode, personId) = filter.person.toArgs()
        return transactionDao.observeFiltered(
            from = filter.from,
            to = filter.to,
            kind = filter.kind,
            categoryId = filter.categoryId,
            accountId = filter.accountId,
            personMode = personMode,
            personId = personId,
            pattern = filter.query?.trim()?.takeIf { it.isNotEmpty() }?.let(::likePattern),
        ).map { rows -> rows.map { it.toDomain() } }
    }

    override fun observeTransaction(id: Long): Flow<MoneyTransaction?> = transactionDao.observeById(id).map { it?.toDomain() }

    override suspend fun getTransaction(id: Long): MoneyTransaction? = transactionDao.getById(id)?.toDomain()

    override suspend fun saveTransaction(transaction: MoneyTransaction): Long = database.withTransaction {
        val now = Instant.now()
        if (transaction.id == 0L) {
            transactionDao.insert(checked(transaction).toEntity(createdAt = now, updatedAt = now))
        } else {
            val clean = checked(transaction.copy(principalMinor = null, interestMinor = null))
            val stored = transactionDao.getById(transaction.id)
                ?: throw IllegalArgumentException("Transaction ${transaction.id} no longer exists")
            // The due it settles isn't part of the edit form: an edit never turns that due unpaid. Nor is
            // how an EMI splits: the interest followed from what was owed, so paying more paid back more.
            val interest = stored.interestMinor?.takeIf { clean.kind == stored.kind }?.coerceAtMost(clean.amountMinor)
            transactionDao.update(
                clean.toEntity(createdAt = stored.createdAt, updatedAt = now).copy(
                    commitmentId = stored.commitmentId,
                    dueDate = stored.dueDate,
                    principalMinor = interest?.let { clean.amountMinor - it },
                    interestMinor = interest,
                ),
            )
            stored.id
        }
    }

    override suspend fun deleteTransaction(id: Long): MoneyTransaction? = database.withTransaction {
        val stored = transactionDao.getById(id) ?: return@withTransaction null
        transactionDao.deleteById(id)
        stored.toDomain()
    }

    override suspend fun restoreTransaction(transaction: MoneyTransaction) {
        database.withTransaction {
            if (transactionDao.getById(transaction.id) != null) return@withTransaction
            // Rows deleted since (a category, a label, a person, a document, a bill) are dropped, not restored.
            val entity = transaction.toEntity(createdAt = transaction.createdAt, updatedAt = transaction.updatedAt).copy(
                categoryId = transaction.categoryId?.takeIf { categoryDao.getById(it) != null },
                accountId = transaction.accountId?.takeIf { accountDao.getById(it) != null },
                toAccountId = transaction.toAccountId?.takeIf { accountDao.getById(it) != null },
                personId = transaction.personId?.takeIf { personDao.getById(it) != null },
                documentId = transaction.documentId?.takeIf { documentDao.getById(it) != null },
                commitmentId = transaction.commitmentId?.takeIf { commitmentDao.getById(it) != null },
            )
            val lostBill = transaction.commitmentId != null && entity.commitmentId == null
            transactionDao.insert(if (lostBill) entity.copy(dueDate = null) else entity)
        }
    }

    override suspend fun lastUsedAccountId(kind: TransactionKind): Long? = transactionDao.lastUsedAccountId(kind)

    /** Validates [transaction] and drops the fields its kind doesn't use. */
    private suspend fun checked(transaction: MoneyTransaction): MoneyTransaction {
        require(transaction.amountMinor > 0) { "Amount must be more than 0" }
        val currency = requireNotNull(Money.currencyOrNull(transaction.currencyCode)) { "Unknown currency ${transaction.currencyCode}" }
        require(transaction.commitmentId == null || transaction.dueDate != null) { "A bill's payment needs the due it settles" }
        val principal = transaction.principalMinor
        val interest = transaction.interestMinor
        require(
            (principal == null && interest == null) ||
                (principal != null && interest != null && principal >= 0 && interest >= 0 && principal + interest == transaction.amountMinor),
        ) { "Principal and interest must add up to the amount" }
        val note = transaction.note?.trim()?.takeIf { it.isNotEmpty() }
        return when (transaction.kind) {
            TransactionKind.TRANSFER -> {
                val from = requireNotNull(transaction.accountId) { "A transfer needs a from label" }
                val to = requireNotNull(transaction.toAccountId) { "A transfer needs a to label" }
                require(from != to) { "A transfer needs two different labels" }
                transaction.copy(currencyCode = currency.currencyCode, categoryId = null, note = note)
            }
            TransactionKind.INCOME, TransactionKind.EXPENSE -> {
                transaction.categoryId?.let { id ->
                    val category = requireNotNull(categoryDao.getById(id)) { "Category $id no longer exists" }
                    require(category.kind == transaction.kind.categoryKind) { "Category $id is for ${category.kind}" }
                }
                transaction.copy(currencyCode = currency.currencyCode, toAccountId = null, note = note)
            }
        }
    }

    override fun observeByDocument(documentId: Long): Flow<List<MoneyTransaction>> =
        transactionDao.observeByDocument(documentId).map { rows -> rows.map { it.toDomain() } }

    // --- Currency ---

    override suspend fun countInCurrency(currencyCode: String): Int =
        transactionDao.countByCurrency(currencyCode) + commitmentDao.countByCurrency(currencyCode) +
            loanDao.countByCurrency(currencyCode) + cardBillDao.countByCurrency(currencyCode) +
            budgetDao.countByCurrency(currencyCode) + debtDao.countByCurrency(currencyCode)

    override suspend fun relabelCurrency(from: String, to: String) {
        val target = requireNotNull(Money.currencyOrNull(to)) { "Unknown currency $to" }.currencyCode
        database.withTransaction {
            val now = Instant.now()
            for (entity in transactionDao.getByCurrency(from)) {
                val amount = relabeled(entity.amountMinor, from, target) ?: continue
                val interest = entity.interestMinor?.let { if (it == 0L) 0 else relabeled(it, from, target) }?.coerceAtMost(amount)
                transactionDao.update(
                    entity.copy(
                        currencyCode = target,
                        amountMinor = amount,
                        principalMinor = interest?.let { amount - it },
                        interestMinor = interest,
                        updatedAt = now,
                    ),
                )
            }
            for (entity in commitmentDao.getByCurrency(from)) {
                val amount = entity.amountMinor?.let { relabeled(it, from, target) ?: continue }
                commitmentDao.update(entity.copy(currencyCode = target, amountMinor = amount))
            }
            for (entity in loanDao.getByCurrency(from)) {
                val principal = relabeled(entity.principalMinor, from, target) ?: continue
                val emi = relabeled(entity.emiMinor, from, target) ?: continue
                loanDao.upsert(entity.copy(currencyCode = target, principalMinor = principal, emiMinor = emi))
                for (event in loanDao.getEvents(entity.documentId)) {
                    loanDao.updateEvent(
                        event.copy(
                            amountMinor = event.amountMinor?.let { relabeled(it, from, target) },
                            newEmiMinor = event.newEmiMinor?.let { relabeled(it, from, target) },
                        ),
                    )
                }
            }
            for (entity in cardBillDao.getByCurrency(from)) {
                val amount = if (entity.amountMinor == 0L) 0 else relabeled(entity.amountMinor, from, target) ?: continue
                cardBillDao.upsertStatement(entity.copy(currencyCode = target, amountMinor = amount))
            }
            for (entity in budgetDao.getByCurrency(from)) {
                val limit = relabeled(entity.limitMinor, from, target) ?: continue
                budgetDao.upsert(entity.copy(currencyCode = target, limitMinor = limit))
            }
            for (entity in debtDao.getByCurrency(from)) {
                val amount = relabeled(entity.amountMinor, from, target) ?: continue
                val repaid = if (entity.repaidMinor == 0L) 0 else (relabeled(entity.repaidMinor, from, target) ?: continue).coerceAtMost(amount)
                debtDao.upsert(entity.copy(currencyCode = target, amountMinor = amount, repaidMinor = repaid, updatedAt = now))
            }
        }
    }

    /** Through the typed form, as currencies differ in decimals (¥ has none). At least 1: never 0. */
    private fun relabeled(amountMinor: Long, from: String, to: String): Long? =
        Money.parseToMinor(Money.toInput(amountMinor, from), to)?.coerceAtLeast(1)

    // --- Summaries ---

    override fun observeTotals(month: YearMonth, currencyCode: String, person: PersonFilter): Flow<MoneyTotals> {
        val (personMode, personId) = person.toArgs()
        return transactionDao.observeTotals(month.atDay(1), month.atEndOfMonth(), currencyCode, personMode, personId)
            .map { MoneyTotals(it.incomeMinor, it.expenseMinor, it.transactionCount, it.otherCurrencyCount) }
    }

    override fun observeCategoryTotals(
        month: YearMonth,
        currencyCode: String,
        kind: TransactionKind,
        person: PersonFilter,
    ): Flow<List<CategoryTotal>> {
        require(kind != TransactionKind.TRANSFER) { "Transfers have no categories" }
        val (personMode, personId) = person.toArgs()
        return transactionDao.observeCategoryTotals(kind, month.atDay(1), month.atEndOfMonth(), currencyCode, personMode, personId)
            .map { rows -> rows.map { CategoryTotal(it.categoryId, it.name, it.iconKey, it.colorHex, it.totalMinor, it.transactionCount) } }
    }

    private fun cleanName(name: String): String = name.trim().also { require(it.isNotEmpty()) { "Name must not be blank" } }

    private companion object {
        const val RECENT_DAYS = 90L
    }
}

/** (personMode, personId) for the DAO queries: 0 everyone, 1 shared (no one set), 2 one person. */
internal fun PersonFilter.toArgs(): Pair<Int, Long> = when (this) {
    PersonFilter.Everyone -> 0 to 0L
    PersonFilter.Shared -> 1 to 0L
    is PersonFilter.Of -> 2 to personId
}

/** `%words%` with LIKE's wildcards escaped (the queries use `ESCAPE '\'`). */
internal fun likePattern(query: String): String {
    val escaped = buildString {
        for (c in query) {
            if (c == '%' || c == '_' || c == '\\') append('\\')
            append(c)
        }
    }
    return "%$escaped%"
}
