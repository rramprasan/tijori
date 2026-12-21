package com.docvault.core.database

import android.content.Context
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.docvault.feature.categories.data.DefaultCategories
import com.docvault.feature.categories.domain.Category
import com.docvault.feature.money.data.MoneyDefaults

/**
 * Schema migrations. SQL is copied from the exported schema JSON (`app/schemas/`), so the
 * migrated database matches what Room builds for a fresh install.
 */
object DatabaseMigrations {

    /**
     * 1 → 2 (section 12, D97): `attachments.recognizedText` (null = not read yet, so every existing
     * file gets read once by the text index job) and the `attachments_fts` index with Room's
     * content-sync triggers.
     */
    val MIGRATION_1_2 = object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE `attachments` ADD COLUMN `recognizedText` TEXT")
            db.execSQL(
                "CREATE VIRTUAL TABLE IF NOT EXISTS `attachments_fts` USING FTS4(`recognizedText` TEXT, tokenize=unicode61, content=`attachments`)",
            )
            db.execSQL(
                "CREATE TRIGGER IF NOT EXISTS room_fts_content_sync_attachments_fts_BEFORE_UPDATE BEFORE UPDATE ON `attachments` " +
                    "BEGIN DELETE FROM `attachments_fts` WHERE `docid`=OLD.`rowid`; END",
            )
            db.execSQL(
                "CREATE TRIGGER IF NOT EXISTS room_fts_content_sync_attachments_fts_BEFORE_DELETE BEFORE DELETE ON `attachments` " +
                    "BEGIN DELETE FROM `attachments_fts` WHERE `docid`=OLD.`rowid`; END",
            )
            db.execSQL(
                "CREATE TRIGGER IF NOT EXISTS room_fts_content_sync_attachments_fts_AFTER_UPDATE AFTER UPDATE ON `attachments` " +
                    "BEGIN INSERT INTO `attachments_fts`(`docid`, `recognizedText`) VALUES (NEW.`rowid`, NEW.`recognizedText`); END",
            )
            db.execSQL(
                "CREATE TRIGGER IF NOT EXISTS room_fts_content_sync_attachments_fts_AFTER_INSERT AFTER INSERT ON `attachments` " +
                    "BEGIN INSERT INTO `attachments_fts`(`docid`, `recognizedText`) VALUES (NEW.`rowid`, NEW.`recognizedText`); END",
            )
            db.execSQL("INSERT INTO `attachments_fts`(`attachments_fts`) VALUES('rebuild')")
        }
    }

    /**
     * 2 → 3 (section 14, D101–D105): the `people` table and `documents.personId` (foreign key,
     * `ON DELETE SET NULL`, indexed). SQLite can add a column with a REFERENCES clause when its
     * default is NULL, so `documents` (and `documents_fts`'s triggers) don't need to be rebuilt.
     * No rows are added: upgraded and fresh installs both start with no family members.
     */
    val MIGRATION_2_3 = object : Migration(2, 3) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `people` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`name` TEXT NOT NULL COLLATE NOCASE, `colorHex` TEXT NOT NULL, `sortOrder` INTEGER NOT NULL, " +
                    "`createdAt` INTEGER NOT NULL)",
            )
            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_people_name` ON `people` (`name`)")
            db.execSQL(
                "ALTER TABLE `documents` ADD COLUMN `personId` INTEGER " +
                    "REFERENCES `people`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL",
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_documents_personId` ON `documents` (`personId`)")
        }
    }

    /**
     * 3 → 4 (section 13, D113–D117): `categories.systemKey` (unique), the `card_details` table and the
     * "Cards" category. If the user already has a category named like it (names are unique, NOCASE)
     * that one is **adopted**: it gets the system key and can no longer be deleted. Otherwise Cards is
     * inserted just before Other. Custom categories are AUTOINCREMENT, so Cards can't get a fixed id
     * like D12; it is found by its key.
     */
    fun migration3To4(context: Context) = object : Migration(3, 4) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE `categories` ADD COLUMN `systemKey` TEXT")
            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_categories_systemKey` ON `categories` (`systemKey`)")
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `card_details` (`documentId` INTEGER NOT NULL, `cardType` TEXT NOT NULL, " +
                    "`network` TEXT NOT NULL, `holderName` TEXT, `last4` TEXT NOT NULL, `numberSealed` BLOB, " +
                    "`expiryMonth` INTEGER NOT NULL, `expiryYear` INTEGER NOT NULL, `statementDay` INTEGER, `dueDay` INTEGER, " +
                    "`creditLimit` INTEGER, `helplinePhone` TEXT, PRIMARY KEY(`documentId`), " +
                    "FOREIGN KEY(`documentId`) REFERENCES `documents`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
            )

            val cards = DefaultCategories.cards
            val name = context.getString(cards.nameRes)
            val adopted = db.query("SELECT id FROM categories WHERE name = ? LIMIT 1", arrayOf<Any>(name)).use { cursor ->
                if (cursor.moveToFirst()) cursor.getLong(0) else null
            }
            if (adopted != null) {
                db.execSQL(
                    "UPDATE categories SET systemKey = ?, isDefault = 1 WHERE id = ?",
                    arrayOf<Any>(cards.systemKey, adopted),
                )
                return
            }
            // Just before Other; everything from Other's place on moves down one.
            val otherSort = db.query("SELECT sortOrder FROM categories WHERE id = ?", arrayOf<Any>(Category.OTHER_ID)).use { cursor ->
                if (cursor.moveToFirst()) cursor.getInt(0) else null
            }
            val sortOrder = otherSort ?: db.query("SELECT COALESCE(MAX(sortOrder), -1) + 1 FROM categories").use { cursor ->
                if (cursor.moveToFirst()) cursor.getInt(0) else 0
            }
            if (otherSort != null) {
                db.execSQL("UPDATE categories SET sortOrder = sortOrder + 1 WHERE sortOrder >= ?", arrayOf<Any>(otherSort))
            }
            db.execSQL(
                "INSERT INTO categories (name, iconKey, colorHex, isDefault, sortOrder, systemKey) VALUES (?, ?, ?, 1, ?, ?)",
                arrayOf<Any>(name, cards.iconKey, cards.colorHex, sortOrder, cards.systemKey),
            )
        }
    }

    /**
     * 4 → 5 (section 17 part A, D138–D144): the Money tables (`money_accounts`, `money_categories`,
     * `money_transactions`) and their seeds: the default categories and the "Cash" label, as a
     * fresh install gets them. Nothing else changes; Money stays hidden until it is turned on.
     */
    fun migration4To5(context: Context) = object : Migration(4, 5) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("CREATE TABLE IF NOT EXISTS `money_accounts` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL COLLATE NOCASE, `type` TEXT NOT NULL, `cardDocumentId` INTEGER, `sortOrder` INTEGER NOT NULL, `isArchived` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, FOREIGN KEY(`cardDocumentId`) REFERENCES `documents`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL )")
            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_money_accounts_name` ON `money_accounts` (`name`)")
            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_money_accounts_cardDocumentId` ON `money_accounts` (`cardDocumentId`)")
            db.execSQL("CREATE TABLE IF NOT EXISTS `money_categories` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `kind` TEXT NOT NULL, `name` TEXT NOT NULL COLLATE NOCASE, `iconKey` TEXT NOT NULL, `colorHex` TEXT NOT NULL, `sortOrder` INTEGER NOT NULL, `systemKey` TEXT)")
            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_money_categories_kind_name` ON `money_categories` (`kind`, `name`)")
            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_money_categories_systemKey` ON `money_categories` (`systemKey`)")
            db.execSQL("CREATE TABLE IF NOT EXISTS `money_transactions` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `kind` TEXT NOT NULL, `amountMinor` INTEGER NOT NULL, `currencyCode` TEXT NOT NULL, `date` INTEGER NOT NULL, `categoryId` INTEGER, `accountId` INTEGER, `toAccountId` INTEGER, `personId` INTEGER, `documentId` INTEGER, `note` TEXT, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, FOREIGN KEY(`categoryId`) REFERENCES `money_categories`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL , FOREIGN KEY(`accountId`) REFERENCES `money_accounts`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL , FOREIGN KEY(`toAccountId`) REFERENCES `money_accounts`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL , FOREIGN KEY(`personId`) REFERENCES `people`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL , FOREIGN KEY(`documentId`) REFERENCES `documents`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL )")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_money_transactions_date` ON `money_transactions` (`date`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_money_transactions_categoryId` ON `money_transactions` (`categoryId`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_money_transactions_accountId` ON `money_transactions` (`accountId`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_money_transactions_toAccountId` ON `money_transactions` (`toAccountId`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_money_transactions_personId` ON `money_transactions` (`personId`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_money_transactions_documentId` ON `money_transactions` (`documentId`)")
            MoneyDefaults.seed(db, context)
        }
    }

    /**
     * 5 → 6 (section 17 part B, D161–D171): bills and subscriptions (`commitments`,
     * `commitment_skips`), and which due a payment settles (`money_transactions.commitmentId`,
     * a foreign key with `ON DELETE SET NULL`, and `.dueDate`). Both columns are added in place, as
     * in 2 → 3, so every entry stays as it is. `commitments` comes first: the column refers to it.
     */
    val migration5To6 = object : Migration(5, 6) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("CREATE TABLE IF NOT EXISTS `commitments` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `title` TEXT NOT NULL, `amountMinor` INTEGER, `isVariable` INTEGER NOT NULL, `currencyCode` TEXT NOT NULL, `frequency` TEXT NOT NULL, `anchorDate` INTEGER NOT NULL, `dueDay` INTEGER NOT NULL, `endDate` INTEGER, `categoryId` INTEGER, `accountId` INTEGER, `personId` INTEGER, `documentId` INTEGER, `autoDebit` INTEGER NOT NULL, `remindDaysBefore` INTEGER, `isActive` INTEGER NOT NULL, `autoRecordedThrough` INTEGER, `remindedOn` INTEGER, `createdAt` INTEGER NOT NULL, FOREIGN KEY(`categoryId`) REFERENCES `money_categories`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL , FOREIGN KEY(`accountId`) REFERENCES `money_accounts`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL , FOREIGN KEY(`personId`) REFERENCES `people`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL , FOREIGN KEY(`documentId`) REFERENCES `documents`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL )")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_commitments_categoryId` ON `commitments` (`categoryId`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_commitments_accountId` ON `commitments` (`accountId`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_commitments_personId` ON `commitments` (`personId`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_commitments_documentId` ON `commitments` (`documentId`)")
            db.execSQL("CREATE TABLE IF NOT EXISTS `commitment_skips` (`commitmentId` INTEGER NOT NULL, `dueDate` INTEGER NOT NULL, PRIMARY KEY(`commitmentId`, `dueDate`), FOREIGN KEY(`commitmentId`) REFERENCES `commitments`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )")
            db.execSQL("ALTER TABLE `money_transactions` ADD COLUMN `commitmentId` INTEGER REFERENCES `commitments`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL")
            db.execSQL("ALTER TABLE `money_transactions` ADD COLUMN `dueDate` INTEGER")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_money_transactions_commitmentId` ON `money_transactions` (`commitmentId`)")
        }
    }

    /**
     * 6 → 7 (section 17 part C, D181–D189): loans (`loan_details`, `loan_events`), how an EMI splits
     * (`money_transactions.principalMinor` and `.interestMinor`, added in place) and the "Loans"
     * category, just before Other. Nothing shows until loans do: the new category is hidden while it
     * is empty.
     *
     * A category named like it that the user made is adopted as Cards was (3 → 4), but stays the
     * user's: it can still be deleted. One of the app's own categories renamed to it isn't adopted;
     * the new one then gets a number ("Loans (2)"), as names are unique.
     */
    fun migration6To7(context: Context) = object : Migration(6, 7) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("CREATE TABLE IF NOT EXISTS `loan_details` (`documentId` INTEGER NOT NULL, `loanType` TEXT NOT NULL, `principalMinor` INTEGER NOT NULL, `currencyCode` TEXT NOT NULL, `annualRateBps` INTEGER NOT NULL, `tenureMonths` INTEGER NOT NULL, `firstEmiDate` INTEGER NOT NULL, `dueDay` INTEGER NOT NULL, `emiMinor` INTEGER NOT NULL, `accountId` INTEGER, `autoDebit` INTEGER NOT NULL, `trackedFrom` INTEGER NOT NULL, `closedOn` INTEGER, `remindDaysBefore` INTEGER, `autoRecordedThrough` INTEGER, `remindedOn` INTEGER, PRIMARY KEY(`documentId`), FOREIGN KEY(`documentId`) REFERENCES `documents`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE , FOREIGN KEY(`accountId`) REFERENCES `money_accounts`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL )")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_loan_details_accountId` ON `loan_details` (`accountId`)")
            db.execSQL("CREATE TABLE IF NOT EXISTS `loan_events` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `loanDocumentId` INTEGER NOT NULL, `date` INTEGER NOT NULL, `kind` TEXT NOT NULL, `amountMinor` INTEGER, `newRateBps` INTEGER, `mode` TEXT NOT NULL, `newEmiMinor` INTEGER, `createdAt` INTEGER NOT NULL, FOREIGN KEY(`loanDocumentId`) REFERENCES `loan_details`(`documentId`) ON UPDATE NO ACTION ON DELETE CASCADE )")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_loan_events_loanDocumentId` ON `loan_events` (`loanDocumentId`)")
            db.execSQL("ALTER TABLE `money_transactions` ADD COLUMN `principalMinor` INTEGER")
            db.execSQL("ALTER TABLE `money_transactions` ADD COLUMN `interestMinor` INTEGER")

            val loans = DefaultCategories.loans
            val base = context.getString(loans.nameRes)
            db.execSQL(
                "UPDATE categories SET systemKey = ? WHERE name = ? AND isDefault = 0 AND systemKey IS NULL",
                arrayOf<Any>(loans.systemKey, base),
            )
            if (db.exists("SELECT 1 FROM categories WHERE systemKey = ?", loans.systemKey)) return
            var name = base
            var n = 2
            while (db.exists("SELECT 1 FROM categories WHERE name = ?", name)) name = "$base (${n++})"
            // Other takes the place after it, with everything below Other.
            db.execSQL(
                "INSERT INTO categories (name, iconKey, colorHex, isDefault, sortOrder, systemKey) " +
                    "SELECT ?, ?, ?, 1, sortOrder, ? FROM categories WHERE id = ${Category.OTHER_ID}",
                arrayOf<Any>(name, loans.iconKey, loans.colorHex, loans.systemKey),
            )
            db.execSQL(
                "UPDATE categories SET sortOrder = sortOrder + 1 WHERE (systemKey IS NULL OR systemKey != ?) " +
                    "AND sortOrder >= (SELECT sortOrder FROM categories WHERE systemKey = ?)",
                arrayOf<Any>(loans.systemKey, loans.systemKey),
            )
        }
    }

    /**
     * 7 → 8 (section 17 part D, D204–D206): what Money keeps about credit cards (`card_billing`) and
     * the statements the user typed (`card_statements`). Both start empty.
     */
    val migration7To8 = object : Migration(7, 8) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("CREATE TABLE IF NOT EXISTS `card_billing` (`cardDocumentId` INTEGER NOT NULL, `trackedFrom` INTEGER NOT NULL, `paymentIsSpending` INTEGER NOT NULL, PRIMARY KEY(`cardDocumentId`), FOREIGN KEY(`cardDocumentId`) REFERENCES `card_details`(`documentId`) ON UPDATE NO ACTION ON DELETE CASCADE )")
            db.execSQL("CREATE TABLE IF NOT EXISTS `card_statements` (`cardDocumentId` INTEGER NOT NULL, `statementDate` INTEGER NOT NULL, `dueDate` INTEGER NOT NULL, `amountMinor` INTEGER NOT NULL, `currencyCode` TEXT NOT NULL, `isSettled` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, PRIMARY KEY(`cardDocumentId`, `statementDate`), FOREIGN KEY(`cardDocumentId`) REFERENCES `card_details`(`documentId`) ON UPDATE NO ACTION ON DELETE CASCADE )")
        }
    }

    /** 8 → 9 (section 17 part D, D225): a monthly limit per expense category. Starts empty. */
    val migration8To9 = object : Migration(8, 9) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("CREATE TABLE IF NOT EXISTS `budgets` (`categoryId` INTEGER NOT NULL, `limitMinor` INTEGER NOT NULL, `currencyCode` TEXT NOT NULL, `notifiedOn` INTEGER, `createdAt` INTEGER NOT NULL, PRIMARY KEY(`categoryId`), FOREIGN KEY(`categoryId`) REFERENCES `money_categories`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )")
        }
    }

    /** 9 → 10 (section 17 part D, D233): money lent and borrowed. Starts empty. */
    val migration9To10 = object : Migration(9, 10) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("CREATE TABLE IF NOT EXISTS `debts` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `direction` TEXT NOT NULL, `name` TEXT NOT NULL COLLATE NOCASE, `amountMinor` INTEGER NOT NULL, `repaidMinor` INTEGER NOT NULL, `currencyCode` TEXT NOT NULL, `date` INTEGER NOT NULL, `remindOn` INTEGER, `remindedOn` INTEGER, `note` TEXT, `settledOn` INTEGER, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL)")
        }
    }

    private fun SupportSQLiteDatabase.exists(sql: String, arg: String): Boolean =
        query(sql, arrayOf<Any>(arg)).use { it.moveToFirst() }

    fun all(context: Context): Array<Migration> = arrayOf(
        MIGRATION_1_2,
        MIGRATION_2_3,
        migration3To4(context),
        migration4To5(context),
        migration5To6,
        migration6To7(context),
        migration7To8,
        migration8To9,
        migration9To10,
    )
}
