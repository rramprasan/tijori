package com.docvault.feature.money.data

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.docvault.feature.documents.data.DocumentEntity
import com.docvault.feature.money.domain.AccountType
import com.docvault.feature.money.domain.MoneyKind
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
 * One income, expense or transfer. Every link is `ON DELETE SET NULL`: deleting a category, a
 * label, a family member or a document never deletes money records.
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
    ],
    indices = [
        Index(value = ["date"]),
        Index(value = ["categoryId"]),
        Index(value = ["accountId"]),
        Index(value = ["toAccountId"]),
        Index(value = ["personId"]),
        Index(value = ["documentId"]),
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
