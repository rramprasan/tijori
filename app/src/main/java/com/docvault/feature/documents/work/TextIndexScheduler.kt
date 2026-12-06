package com.docvault.feature.documents.work

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Enqueues [TextIndexWorker] (section 12) as one unique job. A new request replaces a running one:
 * the worker stores each file's text as it goes and starts from what is still unread, so nothing
 * is lost, files saved meanwhile are included, and requests never pile up. Waits while the battery
 * is low; needs no network.
 */
@Singleton
class TextIndexScheduler @Inject constructor(
    @param:ApplicationContext private val context: Context,
) {
    fun enqueue() {
        val request = OneTimeWorkRequestBuilder<TextIndexWorker>()
            .setConstraints(Constraints.Builder().setRequiresBatteryNotLow(true).build())
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.REPLACE, request)
    }

    private companion object {
        const val WORK_NAME = "text-index"
    }
}
