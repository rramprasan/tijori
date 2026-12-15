package com.docvault.feature.reminders.work

import android.content.Context
import android.util.Log
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.docvault.feature.backup.work.BackupReminder
import com.docvault.feature.money.work.MoneyDueChecker
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.CancellationException

/**
 * Runs [ReminderChecker] once a day (and on demand from the debug menu). The same daily run
 * also records and reminds about bills ([MoneyDueChecker], section 17) and checks the optional
 * monthly "Time to back up" notification (section 7).
 */
@HiltWorker
class ReminderWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted params: WorkerParameters,
    private val checker: ReminderChecker,
    private val moneyDueChecker: MoneyDueChecker,
    private val backupReminder: BackupReminder,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result = try {
        // First, so a failing document check can't keep payments from being recorded. Either one
        // catches up tomorrow if it fails itself.
        val postedMoney = try {
            moneyDueChecker.check()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Money check failed", e)
            0
        }
        val posted = checker.check()
        try {
            backupReminder.notifyIfDue()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Backup reminder check failed", e)
        }
        Result.success(workDataOf(KEY_POSTED to posted + postedMoney))
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        // Local log only (no crash reporting, D1).
        Log.w(TAG, "Reminder check failed", e)
        Result.retry()
    }

    companion object {
        const val KEY_POSTED = "posted"
        private const val TAG = "ReminderWorker"
    }
}
