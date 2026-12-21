package com.docvault.feature.money.data

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.docvault.feature.cards.data.CardDetailsEntity
import com.docvault.feature.documents.data.DocumentEntity
import com.docvault.feature.money.domain.AccountType
import com.docvault.feature.money.domain.CommitmentFrequency
import com.docvault.feature.money.domain.DebtDirection
import com.docvault.feature.money.domain.LoanEventKind
import com.docvault.feature.money.domain.LoanType
import com.docvault.feature.money.domain.MoneyKind
import com.docvault.feature.money.domain.PrepayMode
import com.docvault.feature.money.domain.TransactionKind
import com.docvault.feature.people.data.PersonEntity
import java.time.Instant
import java.time.LocalDate

/**
 * A "Paid with" label (section 17, D139). One label per saved card at most (unique
 * [cardDocumentId]; SQLite allows many NULLs). Deleting the card sets it to NULL, which hides
 * the label from pickers and keeps it on old transactions. Room v5.
 */
@Entity(
    tableName = "money_accounts",
    foreignKeys = [
        ForeignKey(
            entity = DocumentEntity::class,
            parentColumns = ["id"],
            childColumns = ["cardDocumentId"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
    indices = [
        Index(value = ["name"], unique = true),
        Index(value = ["cardDocumentId"], unique = true),
    ],
)
data class MoneyAccountEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** NOCASE: "Cash" == "cash", like category and people names. */
    @ColumnInfo(collate = ColumnInfo.NOCASE) val name: String,
    val type: AccountType,
    val cardDocumentId: Long? = null,
    val sortOrder: Int,
    val isArchived: Boolean = false,
    val createdAt: Instant,
)

/**
 * A money category, separate from document categories. Names are unique per kind ("Other" can
 * be both an income and an expense category). [systemKey] marks the ones the app relies on.
 */
@Entity(
    tableName = "money_categories",
    indices = [
        Index(value = ["kind", "name"], unique = true),
        Index(value = ["systemKey"], unique = true),
    ],
)
data class MoneyCategoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val kind: MoneyKind,
    @ColumnInfo(collate = ColumnInfo.NOCASE) val name: String,
    val iconKey: String,
    val colorHex: String,
    val sortOrder: Int,
    val systemKey: String? = null,
)

/**
 * A bill or subscription that comes back (section 17 part B, Room v6). Its dues are worked out
 * (MoneyDues), never stored. Every link is `ON DELETE SET NULL`, as for transactions.
 */
@Entity(
    tableName = "commitments",
    foreignKeys = [
        ForeignKey(
            entity = MoneyCategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["categoryId"],
            onDelete = ForeignKey.SET_NULL,
        ),
        ForeignKey(
            entity = MoneyAccountEntity::class,
            parentColumns = ["id"],
            childColumns = ["accountId"],
            onDelete = ForeignKey.SET_NULL,
        ),
        ForeignKey(
            entity = PersonEntity::class,
            parentColumns = ["id"],
            childColumns = ["personId"],
            onDelete = ForeignKey.SET_NULL,
        ),
        ForeignKey(
            entity = DocumentEntity::class,
            parentColumns = ["id"],
            childColumns = ["documentId"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
    indices = [
        Index(value = ["categoryId"]),
        Index(value = ["accountId"]),
        Index(value = ["personId"]),
        Index(value = ["documentId"]),
    ],
)
data class CommitmentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    /** > 0, minor units (D6); an estimate or null when [isVariable]. */
    val amountMinor: Long?,
    val isVariable: Boolean,
    /** ISO 4217 (D166). */
    val currencyCode: String,
    val frequency: CommitmentFrequency,
    /** The first due; always the [dueDay] of its month. */
    val anchorDate: LocalDate,
    /** 1–31; shorter months use their last day. */
    val dueDay: Int,
    val endDate: LocalDate?,
    val categoryId: Long?,
    val accountId: Long?,
    val personId: Long?,
    val documentId: Long?,
    val autoDebit: Boolean,
    val remindDaysBefore: Int?,
    val isActive: Boolean,
    /** Dues up to this day are never recorded by themselves (again). */
    val autoRecordedThrough: LocalDate?,
    /** The last day a reminder was shown (D163). */
    val remindedOn: LocalDate?,
    val createdAt: Instant,
)

/** A due the user skipped (D161). Goes with its commitment. */
@Entity(
    tableName = "commitment_skips",
    primaryKeys = ["commitmentId", "dueDate"],
    foreignKeys = [
        ForeignKey(
            entity = CommitmentEntity::class,
            parentColumns = ["id"],
            childColumns = ["commitmentId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class CommitmentSkipEntity(
    val commitmentId: Long,
    val dueDate: LocalDate,
)

/**
 * The loan details of a document in the "Loans" category (section 17 part C, Room v7), 1:1 with the
 * document like `card_details`. The schedule is worked out (LoanSchedule), never stored.
 */
@Entity(
    tableName = "loan_details",
    foreignKeys = [
        ForeignKey(
            entity = DocumentEntity::class,
            parentColumns = ["id"],
            childColumns = ["documentId"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = MoneyAccountEntity::class,
            parentColumns = ["id"],
            childColumns = ["accountId"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
    indices = [Index(value = ["accountId"])],
)
data class LoanDetailsEntity(
    @PrimaryKey val documentId: Long,
    val loanType: LoanType,
    /** > 0, minor units (D6). */
    val principalMinor: Long,
    /** ISO 4217, as for commitments (D166). */
    val currencyCode: String,
    /** 875 = 8.75 % a year. */
    val annualRateBps: Int,
    val tenureMonths: Int,
    /** Always the [dueDay] of its month. */
    val firstEmiDate: LocalDate,
    /** 1–31; shorter months use their last day. */
    val dueDay: Int,
    val emiMinor: Long,
    val accountId: Long?,
    val autoDebit: Boolean,
    /** EMIs due before this day were paid before the loan was added. */
    val trackedFrom: LocalDate,
    val closedOn: LocalDate?,
    val remindDaysBefore: Int?,
    /** EMIs up to this day are never recorded by themselves (again), D169. */
    val autoRecordedThrough: LocalDate?,
    /** The last day a reminder was shown (D163). */
    val remindedOn: LocalDate?,
)

/** A prepayment or a new rate of a loan. Goes with its loan. */
@Entity(
    tableName = "loan_events",
    foreignKeys = [
        ForeignKey(
            entity = LoanDetailsEntity::class,
            parentColumns = ["documentId"],
            childColumns = ["loanDocumentId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["loanDocumentId"])],
)
data class LoanEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val loanDocumentId: Long,
    val date: LocalDate,
    val kind: LoanEventKind,
    val amountMinor: Long?,
    val newRateBps: Int?,
    val mode: PrepayMode,
    /** The bank's figure for the EMI from then on; null = worked out. */
    val newEmiMinor: Long?,
    val createdAt: Instant,
)

/**
 * What Money keeps about a credit card for its bills (section 17 part D, Room v8). A card without a
 * row isn't followed yet. Goes with its card details.
 */
@Entity(
    tableName = "card_billing",
    foreignKeys = [
        ForeignKey(
            entity = CardDetailsEntity::class,
            parentColumns = ["documentId"],
            childColumns = ["cardDocumentId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class CardBillingEntity(
    @PrimaryKey val cardDocumentId: Long,
    /** A statement that was due before this day is never asked for. */
    val trackedFrom: LocalDate,
    /** "Count the bill payment as spending" (D142). */
    val paymentIsSpending: Boolean = false,
)

/** A credit card statement the user typed the amount of (part D, Room v8). Goes with its card details. */
@Entity(
    tableName = "card_statements",
    primaryKeys = ["cardDocumentId", "statementDate"],
    foreignKeys = [
        ForeignKey(
            entity = CardDetailsEntity::class,
            parentColumns = ["documentId"],
            childColumns = ["cardDocumentId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class CardStatementEntity(
    val cardDocumentId: Long,
    val statementDate: LocalDate,
    val dueDate: LocalDate,
    /** Minor units (D6); 0 = nothing to pay. */
    val amountMinor: Long,
    /** ISO 4217, as for commitments (D166). */
    val currencyCode: String,
    /** "Nothing to pay" or "Skip this time". */
    val isSettled: Boolean,
    val createdAt: Instant,
)

/**
 * The monthly limit of an expense category (section 17 part D, Room v9). Goes with its category.
 * [notifiedOn]: the day "budget reached" was told; it counts for its month only.
 */
@Entity(
    tableName = "budgets",
    foreignKeys = [
        ForeignKey(
            entity = MoneyCategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["categoryId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class BudgetEntity(
    @PrimaryKey val categoryId: Long,
    /** Minor units (D6), more than 0. */
    val limitMinor: Long,
    /** ISO 4217, as for commitments (D166). */
    val currencyCode: String,
    val notifiedOn: LocalDate? = null,
    val createdAt: Instant,
)

/**
 * Money lent to or borrowed from someone (section 17 part D, Room v10). [name] is free text, so
 * the table links to nothing (D233). See [com.docvault.feature.money.domain.Debt].
 */
@Entity(tableName = "debts")
data class DebtEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val direction: DebtDirection,
    /** NOCASE, like other names: "Ravi" and "ravi" are one person in a merge. */
    @ColumnInfo(collate = ColumnInfo.NOCASE) val name: String,
    /** Minor units (D6), more than 0. */
    val amountMinor: Long,
    /** 0 up to [amountMinor]. */
    val repaidMinor: Long,
    /** ISO 4217, as for commitments (D166). */
    val currencyCode: String,
    val date: LocalDate,
    val remindOn: LocalDate?,
    val remindedOn: LocalDate?,
    val note: String?,
    val settledOn: LocalDate?,
    val createdAt: Instant,
    val updatedAt: Instant,
)

/**
 * One income, expense or transfer. Every link is `ON DELETE SET NULL`: deleting a category, a
 * label, a family member, a document or a commitment never deletes money records.
 */
@Entity(
    tableName = "money_transactions",
    foreignKeys = [
        ForeignKey(
            entity = MoneyCategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["categoryId"],
            onDelete = ForeignKey.SET_NULL,
        ),
        ForeignKey(
            entity = MoneyAccountEntity::class,
            parentColumns = ["id"],
            childColumns = ["accountId"],
            onDelete = ForeignKey.SET_NULL,
        ),
        ForeignKey(
            entity = MoneyAccountEntity::class,
            parentColumns = ["id"],
            childColumns = ["toAccountId"],
            onDelete = ForeignKey.SET_NULL,
        ),
        ForeignKey(
            entity = PersonEntity::class,
            parentColumns = ["id"],
            childColumns = ["personId"],
            onDelete = ForeignKey.SET_NULL,
        ),
        ForeignKey(
            entity = DocumentEntity::class,
            parentColumns = ["id"],
            childColumns = ["documentId"],
            onDelete = ForeignKey.SET_NULL,
        ),
        ForeignKey(
            entity = CommitmentEntity::class,
            parentColumns = ["id"],
            childColumns = ["commitmentId"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
    indices = [
        Index(value = ["date"]),
        Index(value = ["categoryId"]),
        Index(value = ["accountId"]),
        Index(value = ["toAccountId"]),
        Index(value = ["personId"]),
        Index(value = ["documentId"]),
        Index(value = ["commitmentId"]),
    ],
)
data class MoneyTransactionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val kind: TransactionKind,
    /** > 0, minor units (D6). */
    val amountMinor: Long,
    /** ISO 4217; one currency for all of Money (D143), stored so that can change later. */
    val currencyCode: String,
    val date: LocalDate,
    val categoryId: Long?,
    val accountId: Long?,
    val toAccountId: Long?,
    val personId: Long?,
    val documentId: Long?,
    val note: String?,
    val createdAt: Instant,
    val updatedAt: Instant,
    /** The bill or subscription this pays (part B, Room v6), and which of its dues. */
    val commitmentId: Long? = null,
    val dueDate: LocalDate? = null,
    /** How an EMI or prepayment splits (part C, Room v7): together [amountMinor]; else both null. */
    val principalMinor: Long? = null,
    val interestMinor: Long? = null,
)

/** Query result: a transaction with the names it points at. */
data class MoneyTransactionRow(
    @Embedded val transaction: MoneyTransactionEntity,
    val categoryName: String?,
    val categoryIconKey: String?,
    val categoryColorHex: String?,
    val accountName: String?,
    val toAccountName: String?,
    val personName: String?,
    val documentTitle: String?,
)

/** Query result: a commitment with the names it points at. */
data class CommitmentRow(
    @Embedded val commitment: CommitmentEntity,
    val categoryName: String?,
    val categoryIconKey: String?,
    val categoryColorHex: String?,
    val accountName: String?,
    val personName: String?,
    val documentTitle: String?,
)

/** Query result: a loan with what its document, its "Paid with" label and the EMI category say. */
data class LoanRow(
    @Embedded val loan: LoanDetailsEntity,
    val title: String,
    val lender: String?,
    val personId: Long?,
    val personName: String?,
    val accountName: String?,
    val cardDocumentId: Long?,
    val categoryId: Long?,
    val categoryName: String?,
    val categoryIconKey: String?,
    val categoryColorHex: String?,
)

/** Query result: a budget with its category's name and look. */
data class BudgetRow(
    @Embedded val budget: BudgetEntity,
    val categoryName: String,
    val categoryIconKey: String,
    val categoryColorHex: String,
)

/** Query result: a credit card with what its document, its "Paid with" label and Money say. */
data class BilledCardRow(
    val documentId: Long,
    val title: String,
    val statementDay: Int?,
    val dueDay: Int?,
    val accountId: Long?,
    val personId: Long?,
    val personName: String?,
    val trackedFrom: LocalDate?,
    val paymentIsSpending: Boolean?,
)

data class MoneyAccountWithCount(
    @Embedded val account: MoneyAccountEntity,
    val transactionCount: Int,
)

data class MoneyCategoryWithCount(
    @Embedded val category: MoneyCategoryEntity,
    val transactionCount: Int,
)

data class MoneyTotalsRow(
    val incomeMinor: Long,
    val expenseMinor: Long,
    val transactionCount: Int,
    val otherCurrencyCount: Int,
)

data class CategoryTotalRow(
    val categoryId: Long?,
    val name: String?,
    val iconKey: String?,
    val colorHex: String?,
    val totalMinor: Long,
    val transactionCount: Int,
)
