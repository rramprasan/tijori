package com.docvault.core.database

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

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

    val ALL = arrayOf(MIGRATION_1_2, MIGRATION_2_3)
}
