package com.docvault.feature.backup.data

import com.docvault.feature.categories.data.CategoryEntity
import com.docvault.feature.documents.data.AttachmentEntity
import com.docvault.feature.documents.data.DocumentEntity
import com.docvault.feature.people.data.PersonEntity
import com.docvault.feature.reminders.data.ReminderEntity
import com.docvault.feature.reminders.domain.ReminderRepeat
import com.docvault.feature.reminders.domain.ReminderType
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.time.Instant
import java.time.LocalDate

/**
 * The backup zip (D42):
 * ```
 * manifest.json            BackupManifest (always the first entry)
 * data.json                BackupData: categories, people, documents, attachments, reminders
 * files/<attachmentId>.<ext>   the decrypted original of each attachment
 * skipped.json             optional, last: attachment ids whose file couldn't be read while writing
 * ```
 * JSON (not a copy of the database file) keeps backups readable across schema versions and
 * independent of this device's Keystore. Dates are ISO-8601 strings, enums their names.
 */
internal object BackupFormat {
    const val FORMAT = "tijori-backup"
    /** 2: family members (`people`, `BackupDocument.personId`; section 14). Version 1 still restores. */
    const val FORMAT_VERSION = 2

    const val MANIFEST_ENTRY = "manifest.json"
    const val DATA_ENTRY = "data.json"
    const val SKIPPED_ENTRY = "skipped.json"
    const val FILES_PREFIX = "files/"

    /** Cap for the JSON entries (a personal backup's data.json is far smaller). */
    const val MAX_JSON_BYTES = 64L * 1024 * 1024

    val json = Json {
        ignoreUnknownKeys = true // Newer minor additions don't break older readers.
        prettyPrint = true
        encodeDefaults = true
    }

    fun fileEntryName(attachmentId: Long, extension: String) = "$FILES_PREFIX$attachmentId.$extension"
}

@Serializable
internal data class BackupManifest(
    val format: String,
    val formatVersion: Int,
    val appVersionName: String,
    val appVersionCode: Int,
    val databaseVersion: Int,
    /** ISO-8601 instant. */
    val createdAt: String,
    val categoryCount: Int,
    val documentCount: Int,
    val attachmentCount: Int,
    val reminderCount: Int,
    /** Family members (format 2; 0 in older backups). */
    val personCount: Int = 0,
    /** Plaintext bytes of all files in the backup (restore checks free space with it). */
    val fileBytes: Long,
)

@Serializable
internal data class BackupData(
    val categories: List<BackupCategory> = emptyList(),
    /** Format 2 (section 14). */
    val people: List<BackupPerson> = emptyList(),
    val documents: List<BackupDocument> = emptyList(),
    val attachments: List<BackupAttachment> = emptyList(),
    val reminders: List<BackupReminder> = emptyList(),
)

@Serializable
internal data class BackupCategory(
    val id: Long,
    val name: String,
    val iconKey: String,
    val colorHex: String,
    val isDefault: Boolean,
    val sortOrder: Int,
)

@Serializable
internal data class BackupPerson(
    val id: Long,
    val name: String,
    val colorHex: String,
    val sortOrder: Int,
    /** ISO-8601 instant. */
    val createdAt: String,
)

@Serializable
internal data class BackupDocument(
    val id: Long,
    val title: String,
    val categoryId: Long,
    val provider: String? = null,
    val referenceNumber: String? = null,
    val issueDate: String? = null,
    val expiryDate: String? = null,
    /** Minor units (D6). */
    val amount: Long? = null,
    val currency: String? = null,
    val notes: String? = null,
    val isFavorite: Boolean = false,
    val createdAt: String,
    val updatedAt: String,
    /** The family member's backup id (format 2); null = no one. */
    val personId: Long? = null,
)

@Serializable
internal data class BackupAttachment(
    val id: Long,
    val documentId: Long,
    val displayName: String,
    val mimeType: String,
    /** Zip entry holding the file, e.g. `files/12.pdf`. */
    val file: String,
    val sizeBytes: Long,
    val pageCount: Int? = null,
    val createdAt: String,
)

@Serializable
internal data class BackupReminder(
    val id: Long,
    val documentId: Long,
    val type: String,
    val offsetDays: Int? = null,
    val triggerDate: String,
    val repeat: String = ReminderRepeat.NONE.name,
    val message: String? = null,
    val isEnabled: Boolean = true,
    val lastFiredAt: String? = null,
)

@Serializable
internal data class BackupSkipped(val attachmentIds: List<Long>)

// --- Entities -> backup ---

internal fun CategoryEntity.toBackup() = BackupCategory(id, name, iconKey, colorHex, isDefault, sortOrder)

internal fun PersonEntity.toBackup() = BackupPerson(id, name, colorHex, sortOrder, createdAt.toString())

internal fun DocumentEntity.toBackup() = BackupDocument(
    id = id,
    title = title,
    categoryId = categoryId,
    provider = provider,
    referenceNumber = referenceNumber,
    issueDate = issueDate?.toString(),
    expiryDate = expiryDate?.toString(),
    amount = amount,
    currency = currency,
    notes = notes,
    isFavorite = isFavorite,
    createdAt = createdAt.toString(),
    updatedAt = updatedAt.toString(),
    personId = personId,
)

internal fun AttachmentEntity.toBackup(file: String) = BackupAttachment(
    id = id,
    documentId = documentId,
    displayName = displayName,
    mimeType = mimeType,
    file = file,
    sizeBytes = sizeBytes,
    pageCount = pageCount,
    createdAt = createdAt.toString(),
)

internal fun ReminderEntity.toBackup() = BackupReminder(
    id = id,
    documentId = documentId,
    type = type.name,
    offsetDays = offsetDays,
    triggerDate = triggerDate.toString(),
    repeat = repeat.name,
    message = message,
    isEnabled = isEnabled,
    lastFiredAt = lastFiredAt?.toString(),
)

// --- Backup -> entities (ids and paths are filled in by the importer) ---
// Parsing errors surface as exceptions; the importer reports them as a damaged backup.

internal fun BackupDocument.toEntity(categoryId: Long, personId: Long?) = DocumentEntity(
    title = title.trim().ifEmpty { throw IllegalArgumentException("Document without a title") },
    categoryId = categoryId,
    provider = provider,
    referenceNumber = referenceNumber,
    issueDate = issueDate?.let(LocalDate::parse),
    expiryDate = expiryDate?.let(LocalDate::parse),
    amount = amount,
    currency = currency,
    notes = notes,
    isFavorite = isFavorite,
    createdAt = Instant.parse(createdAt),
    updatedAt = Instant.parse(updatedAt),
    personId = personId,
)

/** Null for reminder kinds this version doesn't know (skipped rather than failing the restore). */
internal fun BackupReminder.toEntityOrNull(documentId: Long): ReminderEntity? {
    val type = ReminderType.entries.firstOrNull { it.name == type } ?: return null
    val repeat = ReminderRepeat.entries.firstOrNull { it.name == repeat } ?: return null
    return ReminderEntity(
        documentId = documentId,
        type = type,
        offsetDays = offsetDays,
        triggerDate = LocalDate.parse(triggerDate),
        repeat = repeat,
        message = message,
        isEnabled = isEnabled,
        lastFiredAt = lastFiredAt?.let(Instant::parse),
    )
}
