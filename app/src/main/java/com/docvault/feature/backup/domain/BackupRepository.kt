package com.docvault.feature.backup.domain

import android.net.Uri
import kotlinx.coroutines.flow.Flow
import java.time.Instant
import java.util.UUID

/**
 * Local backup & restore (section 7). A backup is one file the user saves wherever they like
 * (Downloads, SD card, USB drive) through the system file picker; nothing goes to any cloud.
 *
 * Backups and restores run in a foreground worker. Passwords are only ever kept in memory.
 */
interface BackupRepository {

    /** When the last backup finished successfully; null if never. */
    val lastBackupAt: Flow<Instant?>

    /** The optional monthly "Time to back up" notification. */
    val monthlyReminderEnabled: Flow<Boolean>

    suspend fun setMonthlyReminderEnabled(enabled: Boolean)

    /**
     * Reads the backup file at [source] far enough to check it and its password.
     * @throws BackupException with PASSWORD_REQUIRED (encrypted, [password] null), WRONG_PASSWORD,
     *  NOT_A_BACKUP, NEWER_VERSION, DAMAGED or UNREADABLE.
     */
    suspend fun inspect(source: Uri, password: CharArray?): BackupSummary

    /**
     * Starts writing a backup into [target] (from the "create document" picker). Returns the job id.
     * [cardNumbers] (document id -> digits, read after a fingerprint or PIN) go into a password
     * backup only; they are taken over and wiped when the job ends.
     */
    fun startBackup(target: Uri, password: CharArray?, cardNumbers: Map<Long, CharArray>? = null): UUID

    /** Starts restoring the backup at [source]. Returns the job id. */
    fun startRestore(source: Uri, password: CharArray?, mode: RestoreMode): UUID

    /** One job by id; null while it isn't known yet. */
    fun observeJob(id: UUID): Flow<BackupJob?>

    /** The backup or restore currently queued or running, if any. */
    fun observeActiveJob(): Flow<BackupJob?>

    /** Deletes a file the picker created for a backup that was then cancelled. Best effort. */
    suspend fun discardBackupFile(target: Uri)

    /** Removes the "backup saved / restore complete" notification (the result is shown on screen). */
    fun dismissResultNotification()
}
