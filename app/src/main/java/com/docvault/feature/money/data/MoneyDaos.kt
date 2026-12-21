package com.docvault.feature.money.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import androidx.room.Upsert
import com.docvault.feature.money.domain.MoneyKind
import com.docvault.feature.money.domain.TransactionKind
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

/*
 * Person filters are passed as (personMode, personId), see PersonFilterArgs:
 * 0 = everyone, 1 = shared (no one set), 2 = the person with personId.
 * A categoryId filter of 0 (TransactionFilter.NO_CATEGORY) = no category; transfers never have one.
 * Enum columns hold the enum's name (Converters), so 'INCOME' / 'EXPENSE' can be written in SQL.
 */

@Dao
interface MoneyAccountDao {

    @Query(
        """
        SELECT a.*, (SELECT COUNT(*) FROM money_transactions t WHERE t.accountId = a.id OR t.toAccountId = a.id) AS transactionCount
        FROM money_accounts a
        ORDER BY a.isArchived, a.sortOrder, a.name
        """,
    )
    fun observeAllWithCounts(): Flow<List<MoneyAccountWithCount>>

    @Query("SELECT * FROM money_accounts WHERE id = :id")
    suspend fun getById(id: Long): MoneyAccountEntity?

    @Query("SELECT * FROM money_accounts ORDER BY sortOrder, id")
    suspend fun getAll(): List<MoneyAccountEntity>

    /** Case-insensitive (NOCASE). */
    @Query("SELECT * FROM money_accounts WHERE name = :name LIMIT 1")
    suspend fun getByName(name: String): MoneyAccountEntity?

    @Query("SELECT EXISTS(SELECT 1 FROM money_accounts WHERE name = :name AND id != :excludeId)")
    suspend fun isNameTaken(name: String, excludeId: Long = 0): Boolean

    @Query("SELECT * FROM money_accounts WHERE cardDocumentId = :cardDocumentId LIMIT 1")
    suspend fun getByCard(cardDocumentId: Long): MoneyAccountEntity?

    /** Undo of a card delete: the label points at its card again. */
    @Query("UPDATE money_accounts SET cardDocumentId = :cardDocumentId WHERE id = :id")
    suspend fun relinkCard(id: Long, cardDocumentId: Long)

    @Query("SELECT COALESCE(MAX(sortOrder), -1) FROM money_accounts")
    suspend fun maxSortOrder(): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(account: MoneyAccountEntity): Long

    @Update
    suspend fun update(account: MoneyAccountEntity)

    /** Transactions keep their amounts, with no "Paid with" set (`ON DELETE SET NULL`). */
    @Query("DELETE FROM money_accounts WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM money_accounts")
    suspend fun deleteAll()

    @Query("UPDATE money_accounts SET sortOrder = :sortOrder WHERE id = :id")
    suspend fun updateSortOrder(id: Long, sortOrder: Int)

    @Transaction
    suspend fun reorder(orderedIds: List<Long>) {
        orderedIds.forEachIndexed { index, id -> updateSortOrder(id, index) }
    }
}

@Dao
interface MoneyCategoryDao {

    @Query(
        """
        SELECT c.*, (SELECT COUNT(*) FROM money_transactions t WHERE t.categoryId = c.id) AS transactionCount
        FROM money_categories c
        ORDER BY c.kind, c.sortOrder, c.name
        """,
    )
    fun observeAllWithCounts(): Flow<List<MoneyCategoryWithCount>>

    @Query("SELECT * FROM money_categories WHERE id = :id")
    suspend fun getById(id: Long): MoneyCategoryEntity?

    @Query("SELECT * FROM money_categories ORDER BY kind, sortOrder, id")
    suspend fun getAll(): List<MoneyCategoryEntity>

    /** Case-insensitive (NOCASE). */
    @Query("SELECT * FROM money_categories WHERE kind = :kind AND name = :name LIMIT 1")
    suspend fun getByName(kind: MoneyKind, name: String): MoneyCategoryEntity?

    @Query("SELECT EXISTS(SELECT 1 FROM money_categories WHERE kind = :kind AND name = :name AND id != :excludeId)")
    suspend fun isNameTaken(kind: MoneyKind, name: String, excludeId: Long = 0): Boolean

    @Query("SELECT * FROM money_categories WHERE systemKey = :systemKey LIMIT 1")
    suspend fun getBySystemKey(systemKey: String): MoneyCategoryEntity?

    @Query("SELECT COALESCE(MAX(sortOrder), -1) FROM money_categories WHERE kind = :kind")
    suspend fun maxSortOrder(kind: MoneyKind): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(category: MoneyCategoryEntity): Long

    @Update
    suspend fun update(category: MoneyCategoryEntity)

    /** Transactions keep their amounts, with no category (`ON DELETE SET NULL`). */
    @Query("DELETE FROM money_categories WHERE id = :id AND systemKey IS NULL")
    suspend fun deleteCustomById(id: Long): Int

    @Query("DELETE FROM money_categories")
    suspend fun deleteAll()

    @Query("UPDATE money_categories SET sortOrder = :sortOrder WHERE id = :id")
    suspend fun updateSortOrder(id: Long, sortOrder: Int)

    @Transaction
    suspend fun reorder(orderedIds: List<Long>) {
        orderedIds.forEachIndexed { index, id -> updateSortOrder(id, index) }
    }
}

@Dao
interface CommitmentDao {

    @Query(
        """
        SELECT c.*, k.name AS categoryName, k.iconKey AS categoryIconKey, k.colorHex AS categoryColorHex,
            a.name AS accountName, p.name AS personName, d.title AS documentTitle
        FROM commitments c
        LEFT JOIN money_categories k ON k.id = c.categoryId
        LEFT JOIN money_accounts a ON a.id = c.accountId
        LEFT JOIN people p ON p.id = c.personId
        LEFT JOIN documents d ON d.id = c.documentId
        ORDER BY c.isActive DESC, c.title COLLATE NOCASE, c.id
        """,
    )
    fun observeAll(): Flow<List<CommitmentRow>>

    @Query(
        """
        SELECT c.*, k.name AS categoryName, k.iconKey AS categoryIconKey, k.colorHex AS categoryColorHex,
            a.name AS accountName, p.name AS personName, d.title AS documentTitle
        FROM commitments c
        LEFT JOIN money_categories k ON k.id = c.categoryId
        LEFT JOIN money_accounts a ON a.id = c.accountId
        LEFT JOIN people p ON p.id = c.personId
        LEFT JOIN documents d ON d.id = c.documentId
        ORDER BY c.id
        """,
    )
    suspend fun getAllRows(): List<CommitmentRow>

    @Query("SELECT * FROM commitments WHERE id = :id")
    suspend fun getById(id: Long): CommitmentEntity?

    @Query("SELECT * FROM commitments ORDER BY id")
    suspend fun getAll(): List<CommitmentEntity>

    @Query("SELECT COUNT(*) FROM commitments WHERE currencyCode = :currencyCode")
    suspend fun countByCurrency(currencyCode: String): Int

    @Query("SELECT * FROM commitments WHERE currencyCode = :currencyCode")
    suspend fun getByCurrency(currencyCode: String): List<CommitmentEntity>

    @Query("SELECT id FROM commitments WHERE documentId = :documentId")
    suspend fun idsByDocument(documentId: Long): List<Long>

    /** Undo of a document delete. Leaves out one that got another document meanwhile. */
    @Query("UPDATE commitments SET documentId = :documentId WHERE id = :id AND documentId IS NULL")
    suspend fun relinkDocument(id: Long, documentId: Long)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(commitment: CommitmentEntity): Long

    @Update
    suspend fun update(commitment: CommitmentEntity)

    @Query("UPDATE commitments SET isActive = :isActive WHERE id = :id")
    suspend fun setActive(id: Long, isActive: Boolean)

    @Query("UPDATE commitments SET autoRecordedThrough = :day WHERE id = :id")
    suspend fun setAutoRecordedThrough(id: Long, day: LocalDate)

    @Query("UPDATE commitments SET remindedOn = :day WHERE id IN (:ids)")
    suspend fun setRemindedOn(ids: Collection<Long>, day: LocalDate)

    /** Its payments stay, with no commitment (`ON DELETE SET NULL`); its skips go (`CASCADE`). */
    @Query("DELETE FROM commitments WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM commitments")
    suspend fun deleteAll()

    @Query("SELECT * FROM commitment_skips ORDER BY commitmentId, dueDate")
    fun observeSkips(): Flow<List<CommitmentSkipEntity>>

    @Query("SELECT * FROM commitment_skips ORDER BY commitmentId, dueDate")
    suspend fun getAllSkips(): List<CommitmentSkipEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertSkips(skips: List<CommitmentSkipEntity>)

    @Query("DELETE FROM commitment_skips WHERE commitmentId = :commitmentId AND dueDate = :dueDate")
    suspend fun deleteSkip(commitmentId: Long, dueDate: LocalDate)
}

@Dao
interface LoanDao {

    @Query(
        """
        SELECT l.*, d.title AS title, d.provider AS lender, d.personId AS personId, p.name AS personName,
            a.name AS accountName, a.cardDocumentId AS cardDocumentId,
            k.id AS categoryId, k.name AS categoryName, k.iconKey AS categoryIconKey, k.colorHex AS categoryColorHex
        FROM loan_details l
        JOIN documents d ON d.id = l.documentId
        LEFT JOIN people p ON p.id = d.personId
        LEFT JOIN money_accounts a ON a.id = l.accountId
        LEFT JOIN money_categories k ON k.id = (SELECT id FROM money_categories WHERE systemKey = 'emi' ORDER BY id LIMIT 1)
        ORDER BY d.title COLLATE NOCASE, l.documentId
        """,
    )
    fun observeAllRows(): Flow<List<LoanRow>>

    @Query(
        """
        SELECT l.*, d.title AS title, d.provider AS lender, d.personId AS personId, p.name AS personName,
            a.name AS accountName, a.cardDocumentId AS cardDocumentId,
            k.id AS categoryId, k.name AS categoryName, k.iconKey AS categoryIconKey, k.colorHex AS categoryColorHex
        FROM loan_details l
        JOIN documents d ON d.id = l.documentId
        LEFT JOIN people p ON p.id = d.personId
        LEFT JOIN money_accounts a ON a.id = l.accountId
        LEFT JOIN money_categories k ON k.id = (SELECT id FROM money_categories WHERE systemKey = 'emi' ORDER BY id LIMIT 1)
        ORDER BY l.documentId
        """,
    )
    suspend fun getAllRows(): List<LoanRow>

    @Query("SELECT * FROM loan_details ORDER BY documentId")
    suspend fun getAll(): List<LoanDetailsEntity>

    @Query("SELECT * FROM loan_details WHERE documentId = :documentId")
    suspend fun getByDocument(documentId: Long): LoanDetailsEntity?

    @Query("SELECT COUNT(*) FROM loan_details WHERE currencyCode = :currencyCode")
    suspend fun countByCurrency(currencyCode: String): Int

    @Query("SELECT * FROM loan_details WHERE currencyCode = :currencyCode")
    suspend fun getByCurrency(currencyCode: String): List<LoanDetailsEntity>

    /** An update keeps its events (a replace would delete them). */
    @Upsert
    suspend fun upsert(loan: LoanDetailsEntity)

    /** Its events go too (`ON DELETE CASCADE`); its payments stay. */
    @Query("DELETE FROM loan_details WHERE documentId = :documentId")
    suspend fun deleteByDocument(documentId: Long)

    @Query("SELECT * FROM loan_events ORDER BY date, id")
    fun observeAllEvents(): Flow<List<LoanEventEntity>>

    @Query("SELECT * FROM loan_events WHERE loanDocumentId = :documentId ORDER BY date, id")
    fun observeEvents(documentId: Long): Flow<List<LoanEventEntity>>

    @Query("SELECT * FROM loan_events ORDER BY date, id")
    suspend fun getAllEvents(): List<LoanEventEntity>

    @Query("SELECT * FROM loan_events WHERE loanDocumentId = :documentId ORDER BY date, id")
    suspend fun getEvents(documentId: Long): List<LoanEventEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertEvent(event: LoanEventEntity): Long

    @Update
    suspend fun updateEvent(event: LoanEventEntity)

    @Query("UPDATE loan_details SET autoRecordedThrough = :day WHERE documentId = :documentId")
    suspend fun setAutoRecordedThrough(documentId: Long, day: LocalDate)

    @Query("UPDATE loan_details SET remindedOn = :day WHERE documentId IN (:documentIds)")
    suspend fun setRemindedOn(documentIds: Collection<Long>, day: LocalDate)

    @Query("UPDATE loan_details SET closedOn = :day WHERE documentId = :documentId")
    suspend fun setClosedOn(documentId: Long, day: LocalDate?)

    @Query("DELETE FROM loan_events WHERE id = :id")
    suspend fun deleteEventById(id: Long)
}

@Dao
interface CardBillDao {

    /** Every credit card: only those have bills. */
    @Query(
        """
        SELECT c.documentId AS documentId, d.title AS title, c.statementDay AS statementDay, c.dueDay AS dueDay,
            a.id AS accountId, d.personId AS personId, p.name AS personName,
            b.trackedFrom AS trackedFrom, b.paymentIsSpending AS paymentIsSpending
        FROM card_details c
        JOIN documents d ON d.id = c.documentId
        LEFT JOIN people p ON p.id = d.personId
        LEFT JOIN money_accounts a ON a.cardDocumentId = c.documentId
        LEFT JOIN card_billing b ON b.cardDocumentId = c.documentId
        WHERE c.cardType = 'CREDIT'
        ORDER BY d.title COLLATE NOCASE, c.documentId
        """,
    )
    fun observeCards(): Flow<List<BilledCardRow>>

    @Query("SELECT * FROM card_statements ORDER BY cardDocumentId, statementDate")
    fun observeStatements(): Flow<List<CardStatementEntity>>

    @Query("SELECT * FROM card_statements ORDER BY cardDocumentId, statementDate")
    suspend fun getAllStatements(): List<CardStatementEntity>

    @Query("SELECT * FROM card_statements WHERE cardDocumentId = :documentId ORDER BY statementDate")
    suspend fun getStatements(documentId: Long): List<CardStatementEntity>

    @Query("SELECT * FROM card_statements WHERE cardDocumentId = :documentId AND statementDate = :date")
    suspend fun getStatement(documentId: Long, date: LocalDate): CardStatementEntity?

    @Query("SELECT COUNT(*) FROM card_statements WHERE currencyCode = :currencyCode")
    suspend fun countByCurrency(currencyCode: String): Int

    @Query("SELECT * FROM card_statements WHERE currencyCode = :currencyCode")
    suspend fun getByCurrency(currencyCode: String): List<CardStatementEntity>

    @Upsert
    suspend fun upsertStatement(statement: CardStatementEntity)

    @Query("DELETE FROM card_statements WHERE cardDocumentId = :documentId AND statementDate = :date")
    suspend fun deleteStatement(documentId: Long, date: LocalDate)

    @Query("SELECT * FROM card_billing ORDER BY cardDocumentId")
    suspend fun getAllBilling(): List<CardBillingEntity>

    @Query("SELECT * FROM card_billing WHERE cardDocumentId = :documentId")
    suspend fun getBilling(documentId: Long): CardBillingEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertBilling(billing: CardBillingEntity)

    @Query("UPDATE card_billing SET paymentIsSpending = :on WHERE cardDocumentId = :documentId")
    suspend fun setPaymentIsSpending(documentId: Long, on: Boolean)

    /** Cards that could have bills and aren't followed yet. */
    @Query(
        """
        SELECT documentId FROM card_details
        WHERE cardType = 'CREDIT' AND statementDay IS NOT NULL AND dueDay IS NOT NULL
            AND documentId NOT IN (SELECT cardDocumentId FROM card_billing)
        """,
    )
    suspend fun getUnfollowed(): List<Long>
}

@Dao
interface BudgetDao {

    @Query(
        """
        SELECT b.*, c.name AS categoryName, c.iconKey AS categoryIconKey, c.colorHex AS categoryColorHex
        FROM budgets b JOIN money_categories c ON c.id = b.categoryId
        ORDER BY c.sortOrder, c.id
        """,
    )
    fun observeAll(): Flow<List<BudgetRow>>

    @Query(
        """
        SELECT b.*, c.name AS categoryName, c.iconKey AS categoryIconKey, c.colorHex AS categoryColorHex
        FROM budgets b JOIN money_categories c ON c.id = b.categoryId
        ORDER BY c.sortOrder, c.id
        """,
    )
    suspend fun getAllRows(): List<BudgetRow>

    @Query("SELECT * FROM budgets ORDER BY categoryId")
    suspend fun getAll(): List<BudgetEntity>

    @Query("SELECT * FROM budgets WHERE categoryId = :categoryId")
    suspend fun getByCategory(categoryId: Long): BudgetEntity?

    @Query("SELECT COUNT(*) FROM budgets WHERE currencyCode = :currencyCode")
    suspend fun countByCurrency(currencyCode: String): Int

    @Query("SELECT * FROM budgets WHERE currencyCode = :currencyCode")
    suspend fun getByCurrency(currencyCode: String): List<BudgetEntity>

    @Upsert
    suspend fun upsert(budget: BudgetEntity)

    @Query("UPDATE budgets SET notifiedOn = :day WHERE categoryId IN (:categoryIds)")
    suspend fun setNotifiedOn(categoryIds: Collection<Long>, day: LocalDate)

    @Query("DELETE FROM budgets WHERE categoryId = :categoryId")
    suspend fun deleteByCategory(categoryId: Long)
}

@Dao
interface DebtDao {

    @Query("SELECT * FROM debts ORDER BY date DESC, id DESC")
    fun observeAll(): Flow<List<DebtEntity>>

    @Query("SELECT * FROM debts ORDER BY date DESC, id DESC")
    suspend fun getAll(): List<DebtEntity>

    @Query("SELECT * FROM debts WHERE id = :id")
    suspend fun getById(id: Long): DebtEntity?

    @Upsert
    suspend fun upsert(debt: DebtEntity): Long

    @Query("UPDATE debts SET remindedOn = :day WHERE id IN (:ids)")
    suspend fun setRemindedOn(ids: Collection<Long>, day: LocalDate)

    @Query("DELETE FROM debts WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM debts")
    suspend fun deleteAll()

    @Query("SELECT COUNT(*) FROM debts WHERE currencyCode = :currencyCode")
    suspend fun countByCurrency(currencyCode: String): Int

    @Query("SELECT * FROM debts WHERE currencyCode = :currencyCode")
    suspend fun getByCurrency(currencyCode: String): List<DebtEntity>
}

/** An EMI's payment has the loan's document, the due it settles and how it splits, but no commitment. */
private const val IS_EMI_PAYMENT =
    "commitmentId IS NULL AND documentId IS NOT NULL AND dueDate IS NOT NULL AND principalMinor IS NOT NULL"

/** What can have paid a card's bill: "Mark paid", or any transfer to a card's label (CardBills sorts them out). */
private const val MAY_PAY_CARD =
    "(commitmentId IS NULL AND dueDate IS NOT NULL AND principalMinor IS NULL AND kind != 'INCOME' " +
        "AND documentId IN (SELECT documentId FROM card_details)) " +
        "OR (kind = 'TRANSFER' AND toAccountId IN (SELECT id FROM money_accounts WHERE cardDocumentId IS NOT NULL))"

@Dao
interface MoneyTransactionDao {

    @Query(
        """
        SELECT t.*, c.name AS categoryName, c.iconKey AS categoryIconKey, c.colorHex AS categoryColorHex,
            a.name AS accountName, ta.name AS toAccountName, p.name AS personName, d.title AS documentTitle
        FROM money_transactions t
        LEFT JOIN money_categories c ON c.id = t.categoryId
        LEFT JOIN money_accounts a ON a.id = t.accountId
        LEFT JOIN money_accounts ta ON ta.id = t.toAccountId
        LEFT JOIN people p ON p.id = t.personId
        LEFT JOIN documents d ON d.id = t.documentId
        WHERE t.date BETWEEN :from AND :to
            AND (:kind IS NULL OR t.kind = :kind)
            AND (:categoryId IS NULL OR t.categoryId = :categoryId
                OR (:categoryId = 0 AND t.categoryId IS NULL AND t.kind != 'TRANSFER'))
            AND (:accountId IS NULL OR t.accountId = :accountId OR t.toAccountId = :accountId)
            AND (:personMode = 0 OR (:personMode = 1 AND t.personId IS NULL) OR (:personMode = 2 AND t.personId = :personId))
            AND (:pattern IS NULL OR t.note LIKE :pattern ESCAPE '\' OR c.name LIKE :pattern ESCAPE '\')
        ORDER BY t.date DESC, t.id DESC
        """,
    )
    fun observeFiltered(
        from: LocalDate,
        to: LocalDate,
        kind: TransactionKind?,
        categoryId: Long?,
        accountId: Long?,
        personMode: Int,
        personId: Long,
        pattern: String?,
    ): Flow<List<MoneyTransactionRow>>

    @Query(
        """
        SELECT t.*, c.name AS categoryName, c.iconKey AS categoryIconKey, c.colorHex AS categoryColorHex,
            a.name AS accountName, ta.name AS toAccountName, p.name AS personName, d.title AS documentTitle
        FROM money_transactions t
        LEFT JOIN money_categories c ON c.id = t.categoryId
        LEFT JOIN money_accounts a ON a.id = t.accountId
        LEFT JOIN money_accounts ta ON ta.id = t.toAccountId
        LEFT JOIN people p ON p.id = t.personId
        LEFT JOIN documents d ON d.id = t.documentId
        WHERE t.id = :id
        """,
    )
    fun observeById(id: Long): Flow<MoneyTransactionRow?>

    @Query("SELECT * FROM money_transactions WHERE id = :id")
    suspend fun getById(id: Long): MoneyTransactionEntity?

    /** The payments linked to a document, newest first. */
    @Query("SELECT * FROM money_transactions WHERE documentId = :documentId ORDER BY date DESC, id DESC")
    fun observeByDocument(documentId: Long): Flow<List<MoneyTransactionEntity>>

    @Query("SELECT COUNT(*) FROM money_transactions WHERE currencyCode = :currencyCode")
    suspend fun countByCurrency(currencyCode: String): Int

    @Query("SELECT * FROM money_transactions WHERE currencyCode = :currencyCode")
    suspend fun getByCurrency(currencyCode: String): List<MoneyTransactionEntity>

    @Query("SELECT id FROM money_transactions WHERE documentId = :documentId")
    suspend fun idsByDocument(documentId: Long): List<Long>

    /** Undo of a document delete. Leaves out one that got another document meanwhile. */
    @Query("UPDATE money_transactions SET documentId = :documentId WHERE id = :id AND documentId IS NULL")
    suspend fun relinkDocument(id: Long, documentId: Long)

    /** The payments that settle a due of a commitment (part B). */
    @Query("SELECT * FROM money_transactions WHERE commitmentId IS NOT NULL AND dueDate IS NOT NULL")
    fun observeDuePayments(): Flow<List<MoneyTransactionEntity>>

    @Query("SELECT * FROM money_transactions WHERE commitmentId IS NOT NULL AND dueDate IS NOT NULL")
    suspend fun getDuePayments(): List<MoneyTransactionEntity>

    /** The payments that settle an EMI (part C). */
    @Query("SELECT * FROM money_transactions WHERE $IS_EMI_PAYMENT")
    fun observeEmiPayments(): Flow<List<MoneyTransactionEntity>>

    @Query("SELECT * FROM money_transactions WHERE $IS_EMI_PAYMENT")
    suspend fun getEmiPayments(): List<MoneyTransactionEntity>

    /** The payments of card bills (part D). */
    @Query("SELECT * FROM money_transactions WHERE $MAY_PAY_CARD")
    fun observeCardPayments(): Flow<List<MoneyTransactionEntity>>

    /**
     * What was spent with a card's label after [after] up to [until]: expenses and transfers out of
     * it (cash taken with the card), less refunds. What was paid to the card isn't part of it.
     */
    @Query(
        """
        SELECT COALESCE(SUM(CASE WHEN t.kind = 'INCOME' THEN -t.amountMinor ELSE t.amountMinor END), 0)
        FROM money_transactions t JOIN money_accounts a ON a.id = t.accountId
        WHERE a.cardDocumentId = :cardDocumentId AND t.currencyCode = :currencyCode AND t.date > :after AND t.date <= :until
        """,
    )
    fun observeCardSpending(cardDocumentId: Long, currencyCode: String, after: LocalDate, until: LocalDate): Flow<Long>

    /** Payments that went to a loan outside its EMIs, newest first: prepayments and what closing it cost. */
    @Query(
        """
        SELECT * FROM money_transactions
        WHERE documentId = :documentId AND commitmentId IS NULL AND dueDate IS NULL AND principalMinor IS NOT NULL AND date = :date
        ORDER BY id DESC
        """,
    )
    suspend fun getExtraLoanPayments(documentId: Long, date: LocalDate): List<MoneyTransactionEntity>

    @Query(
        """
        SELECT * FROM money_transactions WHERE commitmentId = :commitmentId AND dueDate IS NOT NULL
        ORDER BY dueDate DESC, date DESC, id DESC LIMIT 1
        """,
    )
    suspend fun lastDuePayment(commitmentId: Long): MoneyTransactionEntity?

    /** Before a commitment is deleted: a due without one would be taken for a card bill's (part D). */
    @Query("UPDATE money_transactions SET dueDate = NULL WHERE commitmentId = :commitmentId")
    suspend fun clearDueDates(commitmentId: Long)

    /** Restore (merge): a payment whose commitment was deleted here and came back with the backup. */
    @Query("UPDATE money_transactions SET commitmentId = :commitmentId, dueDate = :dueDate WHERE id = :id AND commitmentId IS NULL")
    suspend fun relinkCommitment(id: Long, commitmentId: Long, dueDate: LocalDate)

    @Query("SELECT * FROM money_transactions ORDER BY id")
    suspend fun getAll(): List<MoneyTransactionEntity>

    @Query(
        """
        SELECT COALESCE(SUM(CASE WHEN kind = 'INCOME' AND currencyCode = :currencyCode THEN amountMinor ELSE 0 END), 0) AS incomeMinor,
            COALESCE(SUM(CASE WHEN kind = 'EXPENSE' AND currencyCode = :currencyCode THEN amountMinor ELSE 0 END), 0) AS expenseMinor,
            COALESCE(SUM(currencyCode = :currencyCode), 0) AS transactionCount,
            COALESCE(SUM(currencyCode != :currencyCode AND kind != 'TRANSFER'), 0) AS otherCurrencyCount
        FROM money_transactions
        WHERE date BETWEEN :from AND :to
            AND (:personMode = 0 OR (:personMode = 1 AND personId IS NULL) OR (:personMode = 2 AND personId = :personId))
        """,
    )
    fun observeTotals(from: LocalDate, to: LocalDate, currencyCode: String, personMode: Int, personId: Long): Flow<MoneyTotalsRow>

    @Query(
        """
        SELECT t.categoryId AS categoryId, c.name AS name, c.iconKey AS iconKey, c.colorHex AS colorHex,
            SUM(t.amountMinor) AS totalMinor, COUNT(*) AS transactionCount
        FROM money_transactions t
        LEFT JOIN money_categories c ON c.id = t.categoryId
        WHERE t.kind = :kind AND t.currencyCode = :currencyCode AND t.date BETWEEN :from AND :to
            AND (:personMode = 0 OR (:personMode = 1 AND t.personId IS NULL) OR (:personMode = 2 AND t.personId = :personId))
        GROUP BY t.categoryId
        ORDER BY totalMinor DESC
        """,
    )
    fun observeCategoryTotals(
        kind: TransactionKind,
        from: LocalDate,
        to: LocalDate,
        currencyCode: String,
        personMode: Int,
        personId: Long,
    ): Flow<List<CategoryTotalRow>>

    /** Categories used most since [since], for the quick add chips. */
    @Query(
        """
        SELECT categoryId FROM money_transactions
        WHERE kind = :kind AND categoryId IS NOT NULL AND date >= :since
        GROUP BY categoryId ORDER BY COUNT(*) DESC, MAX(createdAt) DESC LIMIT :limit
        """,
    )
    suspend fun mostUsedCategoryIds(kind: TransactionKind, since: LocalDate, limit: Int): List<Long>

    @Query("SELECT accountId FROM money_transactions WHERE kind = :kind AND accountId IS NOT NULL ORDER BY createdAt DESC LIMIT 1")
    suspend fun lastUsedAccountId(kind: TransactionKind): Long?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(transaction: MoneyTransactionEntity): Long

    @Update
    suspend fun update(transaction: MoneyTransactionEntity)

    @Query("DELETE FROM money_transactions WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM money_transactions")
    suspend fun deleteAll()
}
