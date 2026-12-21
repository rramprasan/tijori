package com.docvault.feature.backup.work

import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import android.util.Log
import androidx.core.net.toUri
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.docvault.R
import com.docvault.core.datastore.SettingsRepository
import com.docvault.core.notifications.NotificationHelper
import com.docvault.feature.documents.work.TextIndexScheduler
import com.docvault.feature.backup.data.BackupExporter
import com.docvault.feature.backup.data.BackupImporter
import com.docvault.feature.backup.data.BackupPreferences
import com.docvault.feature.backup.domain.BackupError
import com.docvault.feature.backup.domain.BackupException
import com.docvault.feature.backup.domain.BackupOperation
import com.docvault.feature.backup.domain.BackupResult
import com.docvault.feature.backup.domain.RestoreMode
import com.docvault.feature.backup.ui.messageRes
import com.docvault.feature.reminders.work.ReminderWorkScheduler
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.time.Instant
import java.util.concurrent.atomic.AtomicReference

/**
 * Runs one backup or restore as a foreground job with a progress notification, so big backups
 * finish even if the user leaves the app. Reports progress through WorkManager (the screen
 * shows it) and posts a result notification at the end.
 */
@HiltWorker
class BackupWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted params: WorkerParameters,
    private val exporter: BackupExporter,
    private val importer: BackupImporter,
    private val scheduler: BackupWorkScheduler,
    private val preferences: BackupPreferences,
    private val notifications: NotificationHelper,
    private val reminderWorkScheduler: ReminderWorkScheduler,
    private val textIndexScheduler: TextIndexScheduler,
    private val settingsRepository: SettingsRepository,
) : CoroutineWorker(appContext, params) {

    private data class Progress(val done: Long, val total: Long, val saving: Boolean)

    override suspend fun doWork(): Result {
        val operation = BackupOperation.entries.firstOrNull { it.name == inputData.getString(KEY_OPERATION) }
            ?: return Result.failure(workDataOf(KEY_ERROR to BackupError.UNKNOWN.name))
        val uri = inputData.getString(KEY_URI)?.toUri() ?: return fail(operation, BackupError.UNKNOWN)
        val mode = RestoreMode.entries.firstOrNull { it.name == inputData.getString(KEY_MODE) } ?: RestoreMode.MERGE
        // Missing after a process restart: the password is gone, so don't try again silently.
        val request = scheduler.take(id) ?: return fail(operation, BackupError.INTERRUPTED)

        updateForeground(operation, Progress(0, 0, saving = false))
        return try {
            val result = coroutineScope {
                val progress = AtomicReference(Progress(0, 0, saving = false))
                val reporter = launch {
                    var reported: Progress? = null
                    while (isActive) {
                        delay(PROGRESS_INTERVAL_MS)
                        val current = progress.get()
                        if (current != reported) {
                            report(operation, current)
                            reported = current
                        }
                    }
                }
                val onProgress: (Long, Long) -> Unit = { done, total -> progress.set(Progress(done, total, saving = false)) }
                val result = when (operation) {
                    BackupOperation.BACKUP -> exporter.export(uri, request.password, request.cardNumbers, onProgress).also {
                        preferences.setLastBackupAt(Instant.now())
                    }
                    BackupOperation.RESTORE -> importer.restore(
                        source = uri,
                        password = request.password,
                        mode = mode,
                        onProgress = onProgress,
                        onSaving = { progress.set(Progress(0, 0, saving = true)) },
                    ).also {
                        reminderWorkScheduler.ensureScheduled()
                        // Restored files come without their read text (not in backups): read them again.
                        textIndexScheduler.enqueue()
                        // Section 17: restoring money data turns the Money tab on (the switch isn't in backups).
                        if (it.transactions > 0 || it.commitments > 0 || it.loans > 0 || it.cardStatements > 0 || it.budgets > 0 || it.debts > 0) settingsRepository.setMoneyEnabled(true)
                    }
                }
                reporter.cancel()
                result
            }
            notifications.postBackupNotice(
                NotificationHelper.BACKUP_RESULT_ID,
                applicationContext.getString(
                    if (operation == BackupOperation.BACKUP) R.string.backup_notification_backup_done else R.string.backup_notification_restore_done,
                ),
                applicationContext.resources.getQuantityString(R.plurals.backup_notification_documents, result.documents, result.documents),
            )
            Result.success(result.toData())
        } catch (e: CancellationException) {
            throw e
        } catch (e: BackupException) {
            Log.w(TAG, "$operation failed: ${e.error}", e)
            fail(operation, e.error)
        } catch (e: Exception) {
            // Local log only (no crash reporting, D1).
            Log.w(TAG, "$operation failed", e)
            fail(operation, BackupError.UNKNOWN)
        } finally {
            request.wipe()
        }
    }

    private suspend fun report(operation: BackupOperation, progress: Progress) {
        setProgress(
            workDataOf(KEY_DONE to progress.done, KEY_TOTAL to progress.total, KEY_SAVING to progress.saving),
        )
        updateForeground(operation, progress)
    }

    /**
     * Shows / updates the foreground notification. Android refuses to start a foreground service
     * once the app is in the background (e.g. the user left right after starting); the work then
     * simply runs as normal background work.
     */
    private suspend fun updateForeground(operation: BackupOperation, progress: Progress) {
        val fraction = if (progress.saving || progress.total <= 0) null else progress.done.toFloat() / progress.total
        val title = applicationContext.getString(
            when {
                operation == BackupOperation.BACKUP -> R.string.backup_progress_backing_up
                progress.saving -> R.string.backup_progress_saving
                else -> R.string.backup_progress_restoring
            },
        )
        val notification = notifications.backupProgress(title, fraction)
        val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(NotificationHelper.BACKUP_PROGRESS_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(NotificationHelper.BACKUP_PROGRESS_ID, notification)
        }
        try {
            setForeground(info)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Could not run in the foreground", e)
        }
    }

    private fun fail(operation: BackupOperation, error: BackupError): Result {
        notifications.postBackupNotice(
            NotificationHelper.BACKUP_RESULT_ID,
            applicationContext.getString(
                if (operation == BackupOperation.BACKUP) R.string.backup_failed_title else R.string.restore_failed_title,
            ),
            applicationContext.getString(error.messageRes()),
        )
        return Result.failure(workDataOf(KEY_ERROR to error.name))
    }

    private fun BackupResult.toData() = workDataOf(
        KEY_DOCUMENTS to documents,
        KEY_FILES to files,
        KEY_SKIPPED to skippedFiles,
        KEY_DUPLICATES to duplicates,
        KEY_CATEGORIES to categoriesAdded,
        KEY_TRANSACTIONS to transactions,
        KEY_COMMITMENTS to commitments,
        KEY_LOANS to loans,
    )

    companion object {
        private const val TAG = "BackupWorker"
        private const val PROGRESS_INTERVAL_MS = 500L

        internal const val KEY_OPERATION = "operation"
        internal const val KEY_URI = "uri"
        internal const val KEY_MODE = "mode"

        internal const val KEY_DONE = "done"
        internal const val KEY_TOTAL = "total"
        internal const val KEY_SAVING = "saving"

        internal const val KEY_ERROR = "error"
        internal const val KEY_DOCUMENTS = "documents"
        internal const val KEY_FILES = "files"
        internal const val KEY_SKIPPED = "skipped"
        internal const val KEY_DUPLICATES = "duplicates"
        internal const val KEY_CATEGORIES = "categories"
        internal const val KEY_TRANSACTIONS = "transactions"
        internal const val KEY_COMMITMENTS = "commitments"
        internal const val KEY_LOANS = "loans"
    }
}
