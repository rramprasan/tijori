package com.docvault.feature.backup.domain

import java.io.IOException
import java.time.Instant
import java.util.UUID

/** How a restore treats the data already in the app. */
enum class RestoreMode {
    /** Delete every current document, file, reminder and custom category first. */
    REPLACE,

    /** Add the backup's documents; skip exact duplicates (same title + reference number + category). */
    MERGE,
}

/** What a backup file contains, read from its manifest before restoring. */
data class BackupSummary(
    val createdAt: Instant,
    val appVersion: String,
    val documentCount: Int,
    val fileCount: Int,
    val categoryCount: Int,
    val reminderCount: Int,
    /** Money transactions (section 17). */
    val transactionCount: Int,
    /** Bills and subscriptions (section 17 part B). */
    val commitmentCount: Int,
    /** Loans (section 17 part C). */
    val loanCount: Int,
    val encrypted: Boolean,
)

enum class BackupOperation { BACKUP, RESTORE }

/** Why a backup or restore failed. Stable names: they travel through WorkManager output data. */
enum class BackupError {
    /** The file is encrypted and no password was given. */
    PASSWORD_REQUIRED,
    WRONG_PASSWORD,
    NOT_A_BACKUP,
    /** Written by a newer app version with a format this version can't read. */
    NEWER_VERSION,
    DAMAGED,
    NOT_ENOUGH_SPACE,
    /** The picked file couldn't be opened. */
    UNREADABLE,
    /** The backup file couldn't be written (storage full, USB drive removed, ...). */
    WRITE_FAILED,
    /** The app was stopped while it ran (the password only lives in memory, so it can't resume). */
    INTERRUPTED,
    UNKNOWN,
    ;

    companion object {
        fun fromName(name: String?): BackupError = entries.firstOrNull { it.name == name } ?: UNKNOWN
    }
}

/** A failed backup or restore. An [IOException] so it passes cleanly through zip / stream layers. */
class BackupException(val error: BackupError, cause: Throwable? = null) : IOException(error.name, cause)

/**
 * Outcome of a finished backup or restore.
 *
 * Backup: [documents] and [files] written, [skippedFiles] that couldn't be read.
 * Restore: [documents] and [files] added, [duplicates] skipped (merge), [skippedFiles] missing
 * from the backup or not restorable, [categoriesAdded] new categories.
 */
data class BackupResult(
    val documents: Int = 0,
    val files: Int = 0,
    val skippedFiles: Int = 0,
    val duplicates: Int = 0,
    val categoriesAdded: Int = 0,
    /** Money transactions written or restored (section 17). */
    val transactions: Int = 0,
    /** Bills and subscriptions written or restored (section 17 part B). */
    val commitments: Int = 0,
    /** Loans written or restored (section 17 part C). */
    val loans: Int = 0,
    /** Card statements restored (section 17 part D). Not shown: they come with their cards. */
    val cardStatements: Int = 0,
    /** Budgets restored (section 17 part D). Not shown: they come with their categories. */
    val budgets: Int = 0,
    /** Money lent and borrowed, restored (section 17 part D). Not shown, like budgets (D238). */
    val debts: Int = 0,
)

/** A backup or restore running in the background (or just finished). */
sealed interface BackupJob {
    val id: UUID
    val operation: BackupOperation

    /** [progress] in 0..1, or null while it can't be measured (preparing, saving rows). */
    data class Running(
        override val id: UUID,
        override val operation: BackupOperation,
        val progress: Float?,
    ) : BackupJob

    data class Succeeded(
        override val id: UUID,
        override val operation: BackupOperation,
        val result: BackupResult,
    ) : BackupJob

    data class Failed(
        override val id: UUID,
        override val operation: BackupOperation,
        val error: BackupError,
    ) : BackupJob
}
