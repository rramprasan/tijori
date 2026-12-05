package com.docvault.feature.backup.work

import android.content.Context
import com.docvault.R
import com.docvault.core.notifications.NotificationHelper
import com.docvault.feature.backup.data.BackupPreferences
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.Duration
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The optional monthly "Time to back up" notification. Checked by the daily reminder job
 * (no extra wake-up): due when the reminder is on and neither a backup nor this notification
 * happened in the last [INTERVAL].
 */
@Singleton
class BackupReminder @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val preferences: BackupPreferences,
    private val notifications: NotificationHelper,
) {
    suspend fun notifyIfDue(now: Instant = Instant.now()) {
        val state = preferences.reminderState()
        if (!state.enabled) return
        val since = listOfNotNull(state.lastBackupAt, state.lastShownAt).maxOrNull()
        if (since != null && Duration.between(since, now) < INTERVAL) return
        val posted = notifications.postBackupNotice(
            NotificationHelper.BACKUP_REMINDER_ID,
            context.getString(R.string.backup_reminder_title),
            context.getString(R.string.backup_reminder_text),
        )
        if (posted) preferences.setReminderShownAt(now)
    }

    private companion object {
        val INTERVAL: Duration = Duration.ofDays(30)
    }
}
