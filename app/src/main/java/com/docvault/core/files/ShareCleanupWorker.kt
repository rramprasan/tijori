package com.docvault.core.files

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.util.concurrent.TimeUnit

/**
 * Deletes the plain copies made for "Share" / "Open with" (`cacheDir/share/`, D38). Scheduled
 * after every share, so copies live about an hour: long enough for the receiving app to read
 * them, short enough that decrypted documents don't stay on disk.
 */
@HiltWorker
class ShareCleanupWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted params: WorkerParameters,
    private val fileStore: FileStore,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        fileStore.deleteSharedCopies(MAX_AGE_MILLIS)
        return Result.success()
    }

    companion object {
        val MAX_AGE_MILLIS: Long = TimeUnit.HOURS.toMillis(1)
        private const val WORK_NAME = "share-cleanup"

        /** (Re)starts the timer: runs once, a little over an hour after the latest share. */
        fun schedule(context: Context) {
            val request = OneTimeWorkRequestBuilder<ShareCleanupWorker>()
                .setInitialDelay(MAX_AGE_MILLIS + TimeUnit.MINUTES.toMillis(1), TimeUnit.MILLISECONDS)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.REPLACE, request)
        }
    }
}
