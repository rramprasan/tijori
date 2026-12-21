package com.docvault.core.database

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.docvault.feature.cards.data.CardDao
import com.docvault.feature.cards.data.CardDetailsEntity
import com.docvault.feature.categories.data.CategoryDao
import com.docvault.feature.categories.data.CategoryEntity
import com.docvault.feature.documents.data.AttachmentDao
import com.docvault.feature.documents.data.AttachmentEntity
import com.docvault.feature.documents.data.AttachmentFtsEntity
import com.docvault.feature.documents.data.DocumentDao
import com.docvault.feature.documents.data.DocumentEntity
import com.docvault.feature.documents.data.DocumentFtsEntity
import com.docvault.feature.money.data.BudgetDao
import com.docvault.feature.money.data.BudgetEntity
import com.docvault.feature.money.data.CardBillDao
import com.docvault.feature.money.data.CardBillingEntity
import com.docvault.feature.money.data.CardStatementEntity
import com.docvault.feature.money.data.CommitmentDao
import com.docvault.feature.money.data.CommitmentEntity
import com.docvault.feature.money.data.CommitmentSkipEntity
import com.docvault.feature.money.data.DebtDao
import com.docvault.feature.money.data.DebtEntity
import com.docvault.feature.money.data.LoanDao
import com.docvault.feature.money.data.LoanDetailsEntity
import com.docvault.feature.money.data.LoanEventEntity
import com.docvault.feature.money.data.MoneyAccountDao
import com.docvault.feature.money.data.MoneyAccountEntity
import com.docvault.feature.money.data.MoneyCategoryDao
import com.docvault.feature.money.data.MoneyCategoryEntity
import com.docvault.feature.money.data.MoneyTransactionDao
import com.docvault.feature.money.data.MoneyTransactionEntity
import com.docvault.feature.people.data.PersonDao
import com.docvault.feature.people.data.PersonEntity
import com.docvault.feature.reminders.data.ReminderDao
import com.docvault.feature.reminders.data.ReminderEntity

/**
 * The single Room database. Schema JSON is exported to `app/schemas/` (see app/build.gradle.kts).
 *
 * Any schema change must bump [version] and add a migration; never use destructive migration,
 * the database holds the user's only copy of their document metadata.
 *
 * Opened through SQLCipher (encrypted at rest, see DatabaseEncryption / D39).
 */
@Database(
    entities = [
        CategoryEntity::class,
        DocumentEntity::class,
        DocumentFtsEntity::class,
        AttachmentEntity::class,
        AttachmentFtsEntity::class,
        ReminderEntity::class,
        PersonEntity::class,
        CardDetailsEntity::class,
        MoneyAccountEntity::class,
        MoneyCategoryEntity::class,
        CommitmentEntity::class,
        CommitmentSkipEntity::class,
        MoneyTransactionEntity::class,
        LoanDetailsEntity::class,
        LoanEventEntity::class,
        CardBillingEntity::class,
        CardStatementEntity::class,
        BudgetEntity::class,
        DebtEntity::class,
    ],
    // 2: text read from files + its search index (section 12, D97), see DatabaseMigrations.
    // 3: family members (`people`, `documents.personId`; section 14).
    // 4: cards (`categories.systemKey`, `card_details`; section 13).
    // 5: money (`money_accounts`, `money_categories`, `money_transactions`; section 17 part A).
    // 6: bills and subscriptions (`commitments`, `commitment_skips`, `commitmentId` and `dueDate` on
    //    `money_transactions`; section 17 part B).
    // 7: loans (`loan_details`, `loan_events`, the "Loans" category, `principalMinor` and
    //    `interestMinor` on `money_transactions`; section 17 part C).
    // 8: card bills (`card_billing`, `card_statements`; section 17 part D).
    // 9: budgets (`budgets`; section 17 part D).
    // 10: lend & borrow (`debts`; section 17 part D).
    version = 10,
    exportSchema = true,
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun categoryDao(): CategoryDao
    abstract fun documentDao(): DocumentDao
    abstract fun attachmentDao(): AttachmentDao
    abstract fun reminderDao(): ReminderDao
    abstract fun personDao(): PersonDao
    abstract fun cardDao(): CardDao
    abstract fun moneyAccountDao(): MoneyAccountDao
    abstract fun moneyCategoryDao(): MoneyCategoryDao
    abstract fun moneyTransactionDao(): MoneyTransactionDao
    abstract fun commitmentDao(): CommitmentDao
    abstract fun loanDao(): LoanDao
    abstract fun cardBillDao(): CardBillDao
    abstract fun budgetDao(): BudgetDao
    abstract fun debtDao(): DebtDao

    companion object {
        const val NAME = "docvault.db"
    }
}
