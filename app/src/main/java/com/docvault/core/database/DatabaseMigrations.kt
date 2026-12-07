package com.docvault.core.database

import android.content.Context
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.docvault.feature.categories.data.DefaultCategories
import com.docvault.feature.categories.domain.Category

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

    fun all(context: Context): Array<Migration> = arrayOf(MIGRATION_1_2, MIGRATION_2_3, migration3To4(context))
}
