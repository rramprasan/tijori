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
    ],
    // 2: text read from files + its search index (section 12, D97), see DatabaseMigrations.
    // 3: family members (`people`, `documents.personId`; section 14).
    // 4: cards (`categories.systemKey`, `card_details`; section 13).
    version = 4,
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

    companion object {
        const val NAME = "docvault.db"
    }
}
