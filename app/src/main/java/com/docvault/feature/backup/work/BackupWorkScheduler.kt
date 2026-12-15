package com.docvault.feature.backup.work

import android.content.Context
import android.net.Uri
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.docvault.feature.backup.domain.BackupError
import com.docvault.feature.backup.domain.BackupJob
import com.docvault.feature.backup.domain.BackupOperation
import com.docvault.feature.backup.domain.BackupResult
import com.docvault.feature.backup.domain.RestoreMode
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Starts backups / restores as unique WorkManager work (one at a time) and maps WorkManager's
 * state to [BackupJob].
 *
 * The password never goes into the work request: WorkManager stores input data in its own
 * plain database. It is kept here in memory, keyed by the work id, and handed to the worker once.
 * If the process dies, the password is gone and the worker reports INTERRUPTED (D44). Full card
 * numbers for a password backup (section 13) are handled the same way.
 */
@Singleton
class BackupWorkScheduler @Inject constructor(
    @param:ApplicationContext private val context: Context,
) {
    private val workManager: WorkManager get() = WorkManager.getInstance(context)
    private val requests = ConcurrentHashMap<UUID, Request>()

    /**
     * What the worker needs besides its input data. [password] is a private copy and
     * [cardNumbers] (document id -> digits) are handed over; the worker wipes both.
     */
    class Request(val password: CharArray?, val cardNumbers: Map<Long, CharArray>?) {
        fun wipe() {
            password?.fill('\u0000')
            cardNumbers?.values?.forEach { it.fill('\u0000') }
        }
    }

    /** [cardNumbers] is taken over (not copied): the caller must not use or wipe it afterwards. */
    fun enqueue(
        operation: BackupOperation,
        uri: Uri,
        password: CharArray?,
        mode: RestoreMode?,
        cardNumbers: Map<Long, CharArray>? = null,
    ): UUID {
        val work = OneTimeWorkRequestBuilder<BackupWorker>()
            .setInputData(
                workDataOf(
                    BackupWorker.KEY_OPERATION to operation.name,
                    BackupWorker.KEY_URI to uri.toString(),
                    BackupWorker.KEY_MODE to mode?.name,
                ),
            )
            .addTag(TAG_PREFIX + operation.name)
            .build()
        requests[work.id] = Request(password?.copyOf(), cardNumbers)
        // KEEP: the screen only offers to start while nothing is running.
        workManager.enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.KEEP, work)
        return work.id
    }

    /** The in-memory part of a request; null if this process didn't start it (it was restarted). */
    fun take(id: UUID): Request? = requests.remove(id)

    fun observe(id: UUID): Flow<BackupJob?> = workManager.getWorkInfoByIdFlow(id).map { it?.toJob() }

    fun observeActive(): Flow<BackupJob?> = workManager.getWorkInfosForUniqueWorkFlow(WORK_NAME)
        .map { infos -> infos.firstOrNull { !it.state.isFinished }?.toJob() }

    private fun WorkInfo.toJob(): BackupJob? {
        val operation = tags.firstNotNullOfOrNull { tag ->
            BackupOperation.entries.firstOrNull { TAG_PREFIX + it.name == tag }
        } ?: return null
        return when (state) {
            WorkInfo.State.ENQUEUED, WorkInfo.State.RUNNING, WorkInfo.State.BLOCKED -> {
                val done = progress.getLong(BackupWorker.KEY_DONE, 0)
                val total = progress.getLong(BackupWorker.KEY_TOTAL, 0)
                val saving = progress.getBoolean(BackupWorker.KEY_SAVING, false)
                val fraction = if (saving || total <= 0) null else (done.toFloat() / total).coerceIn(0f, 1f)
                BackupJob.Running(id, operation, fraction)
            }
            WorkInfo.State.SUCCEEDED -> BackupJob.Succeeded(
                id,
                operation,
                BackupResult(
                    documents = outputData.getInt(BackupWorker.KEY_DOCUMENTS, 0),
                    files = outputData.getInt(BackupWorker.KEY_FILES, 0),
                    skippedFiles = outputData.getInt(BackupWorker.KEY_SKIPPED, 0),
                    duplicates = outputData.getInt(BackupWorker.KEY_DUPLICATES, 0),
                    categoriesAdded = outputData.getInt(BackupWorker.KEY_CATEGORIES, 0),
                    transactions = outputData.getInt(BackupWorker.KEY_TRANSACTIONS, 0),
                    commitments = outputData.getInt(BackupWorker.KEY_COMMITMENTS, 0),
                    loans = outputData.getInt(BackupWorker.KEY_LOANS, 0),
                ),
            )
            WorkInfo.State.FAILED -> BackupJob.Failed(id, operation, BackupError.fromName(outputData.getString(BackupWorker.KEY_ERROR)))
            WorkInfo.State.CANCELLED -> BackupJob.Failed(id, operation, BackupError.INTERRUPTED)
        }
    }

    private companion object {
        const val WORK_NAME = "backup-restore"
        const val TAG_PREFIX = "backup-op:"
    }
}
