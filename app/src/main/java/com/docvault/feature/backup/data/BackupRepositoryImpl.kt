package com.docvault.feature.backup.data

import android.net.Uri
import com.docvault.core.notifications.NotificationHelper
import com.docvault.feature.backup.domain.BackupJob
import com.docvault.feature.backup.domain.BackupOperation
import com.docvault.feature.backup.domain.BackupRepository
import com.docvault.feature.backup.domain.BackupSummary
import com.docvault.feature.backup.domain.RestoreMode
import com.docvault.feature.backup.work.BackupWorkScheduler
import kotlinx.coroutines.flow.Flow
import java.time.Instant
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class BackupRepositoryImpl @Inject constructor(
    private val preferences: BackupPreferences,
    private val importer: BackupImporter,
    private val exporter: BackupExporter,
    private val scheduler: BackupWorkScheduler,
    private val notifications: NotificationHelper,
) : BackupRepository {

    override val lastBackupAt: Flow<Instant?> = preferences.lastBackupAt

    override val monthlyReminderEnabled: Flow<Boolean> = preferences.reminderEnabled

    override suspend fun setMonthlyReminderEnabled(enabled: Boolean) = preferences.setReminderEnabled(enabled)

    override suspend fun inspect(source: Uri, password: CharArray?): BackupSummary = importer.inspect(source, password)

    override fun startBackup(target: Uri, password: CharArray?, cardNumbers: Map<Long, CharArray>?): UUID =
        scheduler.enqueue(BackupOperation.BACKUP, target, password, mode = null, cardNumbers = cardNumbers)

    override fun startRestore(source: Uri, password: CharArray?, mode: RestoreMode): UUID =
        scheduler.enqueue(BackupOperation.RESTORE, source, password, mode)

    override fun observeJob(id: UUID): Flow<BackupJob?> = scheduler.observe(id)

    override fun observeActiveJob(): Flow<BackupJob?> = scheduler.observeActive()

    override suspend fun discardBackupFile(target: Uri) = exporter.discard(target)

    override fun dismissResultNotification() = notifications.cancel(NotificationHelper.BACKUP_RESULT_ID)
}
