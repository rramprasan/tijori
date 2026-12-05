package com.docvault.feature.reminders.data

import com.docvault.core.datastore.SettingsRepository
import com.docvault.feature.reminders.domain.ReminderDefaults
import com.docvault.feature.reminders.domain.ReminderRepeat
import com.docvault.feature.reminders.domain.ReminderType
import kotlinx.coroutines.flow.first
import java.time.Instant
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Keeps a document's automatic [ReminderType.EXPIRY] reminders in line with its expiry date:
 * one per offset in [ReminderDefaults.expiryOffsets]: the "days before" chosen in Settings
 * (default 30, 7, 1), plus on the day and the day after; `triggerDate = expiryDate - offsetDays`.
 * A changed setting applies to documents whose date is set or changed afterwards.
 *
 * Called by `DocumentRepository.save` inside its transaction, only when the expiry date is new,
 * changed or cleared. So a reminder the user deleted stays deleted until the date changes,
 * and toggled-off reminders keep their switch when the date moves.
 *
 * Trigger dates already in the past (D31):
 * - if the expiry date is still ahead, a past reminder fires once on the next check (e.g. expiry
 *   in 10 days: the 30-day reminder fires on the next check, catching up), unless it already did;
 * - if the expiry date itself has passed, past reminders are marked as handled: no notifications
 *   for something that expired long ago.
 */
@Singleton
class ReminderScheduler @Inject constructor(
    private val reminderDao: ReminderDao,
    private val settingsRepository: SettingsRepository,
) {

    suspend fun syncExpiryReminders(
        documentId: Long,
        expiryDate: LocalDate?,
        today: LocalDate = LocalDate.now(),
        now: Instant = Instant.now(),
    ) {
        val existing = reminderDao.getByDocumentAndType(documentId, ReminderType.EXPIRY)
        if (expiryDate == null) {
            if (existing.isNotEmpty()) reminderDao.deleteAll(existing)
            return
        }

        val offsets = ReminderDefaults.expiryOffsets(settingsRepository.settings.first().reminderDaysBefore)
        val byOffset = existing.groupBy { it.offsetDays }
        // Offsets no longer in use (setting changed) and any duplicates go.
        val obsolete = existing.filter { it.offsetDays !in offsets } +
            byOffset.values.flatMap { it.drop(1) }
        if (obsolete.isNotEmpty()) reminderDao.deleteAll(obsolete.distinctBy { it.id })

        for (offset in offsets) {
            val trigger = expiryDate.minusDays(offset.toLong())
            val current = byOffset[offset]?.firstOrNull()
            if (current != null && current.triggerDate == trigger) continue

            val handled = when {
                trigger >= today -> false
                expiryDate < today -> true
                else -> current?.lastFiredAt != null
            }
            val lastFiredAt = if (handled) now else null

            if (current == null) {
                reminderDao.insert(
                    ReminderEntity(
                        documentId = documentId,
                        type = ReminderType.EXPIRY,
                        offsetDays = offset,
                        triggerDate = trigger,
                        repeat = ReminderRepeat.NONE,
                        message = null,
                        isEnabled = true,
                        lastFiredAt = lastFiredAt,
                    ),
                )
            } else {
                reminderDao.update(current.copy(triggerDate = trigger, lastFiredAt = lastFiredAt))
            }
        }
    }
}
