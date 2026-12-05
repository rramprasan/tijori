package com.docvault.feature.reminders.work

import android.content.Context
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.docvault.core.datastore.SettingsRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import java.time.Duration
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Enqueues the daily reminder check (D4): a unique periodic work request, kept across app
 * starts (KEEP) and reboots (WorkManager reschedules it itself). No constraints, so it never
 * waits for a network. The time of day comes from Settings (section 8).
 */
@Singleton
class ReminderWorkScheduler @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val settingsRepository: SettingsRepository,
) {
    private val workManager: WorkManager get() = WorkManager.getInstance(context)

    /**
     * Called on every app start (and after a restore). The first run is delayed to the next
     * reminder time (default 9:00), then it repeats every 24 hours (Android may shift it a bit
     * to save battery). An already enqueued job is kept.
     */
    suspend fun ensureScheduled() {
        enqueue(settingsRepository.settings.first().reminderTime, ExistingPeriodicWorkPolicy.KEEP)
    }

    /** The reminder time changed: replace the job so its first run moves to the new time. */
    fun reschedule(checkTime: LocalTime) {
        enqueue(checkTime, ExistingPeriodicWorkPolicy.CANCEL_AND_REENQUEUE)
    }

    private fun enqueue(checkTime: LocalTime, policy: ExistingPeriodicWorkPolicy) {
        val request = PeriodicWorkRequestBuilder<ReminderWorker>(1, TimeUnit.DAYS)
            .setInitialDelay(delayUntil(checkTime))
            .build()
        workManager.enqueueUniquePeriodicWork(DAILY_WORK, policy, request)
    }

    /** Debug: runs the check now and waits for it. Returns notifications posted, or null if it failed. */
    suspend fun runNow(): Int? {
        val request = OneTimeWorkRequestBuilder<ReminderWorker>().build()
        workManager.enqueueUniqueWork(NOW_WORK, ExistingWorkPolicy.REPLACE, request)
        val info = workManager.getWorkInfoByIdFlow(request.id).first { it?.state?.isFinished == true }
        return info?.outputData?.getInt(ReminderWorker.KEY_POSTED, -1)?.takeIf { it >= 0 }
    }

    private fun delayUntil(time: LocalTime, now: LocalDateTime = LocalDateTime.now()): Duration {
        val todayAt = now.toLocalDate().atTime(time)
        val next = if (now.isBefore(todayAt)) todayAt else todayAt.plusDays(1)
        return Duration.between(now, next)
    }

    private companion object {
        const val DAILY_WORK = "reminder-check-daily"
        const val NOW_WORK = "reminder-check-now"
    }
}
