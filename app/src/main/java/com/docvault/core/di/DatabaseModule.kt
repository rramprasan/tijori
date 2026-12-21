package com.docvault.core.di

import android.content.Context
import androidx.room.Room
import com.docvault.core.database.AppDatabase
import com.docvault.core.database.DatabaseEncryption
import com.docvault.core.database.DatabaseMigrations
import com.docvault.core.database.SeedDatabaseCallback
import com.docvault.feature.backup.data.BackupRepositoryImpl
import com.docvault.feature.cards.data.CardDao
import com.docvault.feature.cards.data.CardRepositoryImpl
import com.docvault.feature.cards.domain.CardRepository
import com.docvault.feature.backup.domain.BackupRepository
import com.docvault.feature.categories.data.CategoryDao
import com.docvault.feature.categories.data.CategoryRepositoryImpl
import com.docvault.feature.categories.domain.CategoryRepository
import com.docvault.feature.documents.data.AttachmentDao
import com.docvault.feature.documents.data.DocumentDao
import com.docvault.feature.documents.data.DocumentRepositoryImpl
import com.docvault.feature.documents.data.PendingFilesRepositoryImpl
import com.docvault.feature.documents.domain.DocumentRepository
import com.docvault.feature.documents.domain.PendingFilesRepository
import com.docvault.feature.money.data.BudgetDao
import com.docvault.feature.money.data.BudgetRepositoryImpl
import com.docvault.feature.money.data.CardBillDao
import com.docvault.feature.money.data.CardBillRepositoryImpl
import com.docvault.feature.money.data.CommitmentDao
import com.docvault.feature.money.data.DebtDao
import com.docvault.feature.money.data.DebtRepositoryImpl
import com.docvault.feature.money.data.CommitmentRepositoryImpl
import com.docvault.feature.money.data.LoanDao
import com.docvault.feature.money.data.LoanRepositoryImpl
import com.docvault.feature.money.data.MoneyAccountDao
import com.docvault.feature.money.data.MoneyCategoryDao
import com.docvault.feature.money.data.MoneyRepositoryImpl
import com.docvault.feature.money.data.MoneyTransactionDao
import com.docvault.feature.money.domain.BudgetRepository
import com.docvault.feature.money.domain.CardBillRepository
import com.docvault.feature.money.domain.CommitmentRepository
import com.docvault.feature.money.domain.DebtRepository
import com.docvault.feature.money.domain.LoanRepository
import com.docvault.feature.money.domain.MoneyRepository
import com.docvault.feature.people.data.PersonDao
import com.docvault.feature.people.data.PersonRepositoryImpl
import com.docvault.feature.people.domain.PersonRepository
import com.docvault.feature.reminders.data.ReminderDao
import com.docvault.feature.reminders.data.ReminderPreferencesRepositoryImpl
import com.docvault.feature.reminders.data.ReminderRepositoryImpl
import com.docvault.feature.reminders.domain.ReminderPreferencesRepository
import com.docvault.feature.reminders.domain.ReminderRepository
import com.docvault.feature.search.data.RecentSearchesRepositoryImpl
import com.docvault.feature.security.data.SecuritySettingsRepositoryImpl
import com.docvault.feature.security.domain.SecuritySettingsRepository
import com.docvault.feature.search.domain.RecentSearchesRepository
import com.docvault.core.datastore.SettingsRepository
import com.docvault.core.datastore.SettingsRepositoryImpl
import com.docvault.feature.settings.data.StorageRepositoryImpl
import com.docvault.feature.settings.domain.StorageRepository
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/** Provides the Room database (encrypted with SQLCipher, section 6) and its DAOs. */
@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideDatabase(
        @ApplicationContext context: Context,
        encryption: DatabaseEncryption,
    ): AppDatabase =
        Room.databaseBuilder(context, AppDatabase::class.java, AppDatabase.NAME)
            .openHelperFactory(encryption.openHelperFactory())
            .addCallback(SeedDatabaseCallback(context))
            .addMigrations(*DatabaseMigrations.all(context))
            // No fallbackToDestructiveMigration(): user data must survive schema changes.
            .build()

    @Provides
    fun provideCategoryDao(db: AppDatabase): CategoryDao = db.categoryDao()

    @Provides
    fun provideDocumentDao(db: AppDatabase): DocumentDao = db.documentDao()

    @Provides
    fun provideAttachmentDao(db: AppDatabase): AttachmentDao = db.attachmentDao()

    @Provides
    fun provideReminderDao(db: AppDatabase): ReminderDao = db.reminderDao()

    @Provides
    fun providePersonDao(db: AppDatabase): PersonDao = db.personDao()

    @Provides
    fun provideCardDao(db: AppDatabase): CardDao = db.cardDao()

    @Provides
    fun provideMoneyAccountDao(db: AppDatabase): MoneyAccountDao = db.moneyAccountDao()

    @Provides
    fun provideMoneyCategoryDao(db: AppDatabase): MoneyCategoryDao = db.moneyCategoryDao()

    @Provides
    fun provideMoneyTransactionDao(db: AppDatabase): MoneyTransactionDao = db.moneyTransactionDao()

    @Provides
    fun provideCommitmentDao(db: AppDatabase): CommitmentDao = db.commitmentDao()

    @Provides
    fun provideLoanDao(db: AppDatabase): LoanDao = db.loanDao()

    @Provides
    fun provideCardBillDao(db: AppDatabase): CardBillDao = db.cardBillDao()

    @Provides
    fun provideBudgetDao(db: AppDatabase): BudgetDao = db.budgetDao()

    @Provides
    fun provideDebtDao(db: AppDatabase): DebtDao = db.debtDao()
}

/** Binds repository interfaces (domain) to their implementations (data: Room, DataStore). */
@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {

    @Binds
    @Singleton
    abstract fun bindCategoryRepository(impl: CategoryRepositoryImpl): CategoryRepository

    @Binds
    @Singleton
    abstract fun bindDocumentRepository(impl: DocumentRepositoryImpl): DocumentRepository

    @Binds
    @Singleton
    abstract fun bindPendingFilesRepository(impl: PendingFilesRepositoryImpl): PendingFilesRepository

    @Binds
    @Singleton
    abstract fun bindReminderRepository(impl: ReminderRepositoryImpl): ReminderRepository

    @Binds
    @Singleton
    abstract fun bindReminderPreferencesRepository(impl: ReminderPreferencesRepositoryImpl): ReminderPreferencesRepository

    @Binds
    @Singleton
    abstract fun bindSecuritySettingsRepository(impl: SecuritySettingsRepositoryImpl): SecuritySettingsRepository

    @Binds
    @Singleton
    abstract fun bindRecentSearchesRepository(impl: RecentSearchesRepositoryImpl): RecentSearchesRepository

    @Binds
    @Singleton
    abstract fun bindSettingsRepository(impl: SettingsRepositoryImpl): SettingsRepository

    @Binds
    @Singleton
    abstract fun bindStorageRepository(impl: StorageRepositoryImpl): StorageRepository

    @Binds
    @Singleton
    abstract fun bindBackupRepository(impl: BackupRepositoryImpl): BackupRepository

    @Binds
    @Singleton
    abstract fun bindPersonRepository(impl: PersonRepositoryImpl): PersonRepository

    @Binds
    @Singleton
    abstract fun bindCardRepository(impl: CardRepositoryImpl): CardRepository

    @Binds
    @Singleton
    abstract fun bindMoneyRepository(impl: MoneyRepositoryImpl): MoneyRepository

    @Binds
    @Singleton
    abstract fun bindCommitmentRepository(impl: CommitmentRepositoryImpl): CommitmentRepository

    @Binds
    @Singleton
    abstract fun bindLoanRepository(impl: LoanRepositoryImpl): LoanRepository

    @Binds
    @Singleton
    abstract fun bindCardBillRepository(impl: CardBillRepositoryImpl): CardBillRepository

    @Binds
    @Singleton
    abstract fun bindBudgetRepository(impl: BudgetRepositoryImpl): BudgetRepository

    @Binds
    @Singleton
    abstract fun bindDebtRepository(impl: DebtRepositoryImpl): DebtRepository
}
