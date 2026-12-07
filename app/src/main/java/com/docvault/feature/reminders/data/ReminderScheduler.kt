package com.docvault.feature.reminders.data

import com.docvault.core.datastore.SettingsRepository
import com.docvault.feature.cards.domain.CardBillDates
import com.docvault.feature.reminders.domain.ReminderDefaults
import com.docvault.feature.reminders.domain.ReminderRepeat
import com.docvault.feature.reminders.domain.ReminderType
import kotlinx.coroutines.flow.first
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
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

    /**
     * Keeps the credit card bill reminder of [documentId] in step with the card's [dueDay]
     * (section 13): one [ReminderType.CARD_BILL] row, the setting's days before the next due date,
     * repeating monthly. Null removes it (not a credit card, or no due day).
     *
     * Left alone while it already points at a due date on [dueDay] with the current offset, so a
     * switched-off reminder stays off and a fired one doesn't fire again (like D31). When the day
     * or the offset changes, it moves to the next due date and keeps its switch. If that due date
     * is closer than the offset, it fires at the next check (the bill is still ahead).
     */
    suspend fun syncCardBillReminder(
        documentId: Long,
        dueDay: Int?,
        today: LocalDate = LocalDate.now(),
    ) {
        val existing = reminderDao.getByDocumentAndType(documentId, ReminderType.CARD_BILL)
        if (dueDay == null) {
            if (existing.isNotEmpty()) reminderDao.deleteAll(existing)
            return
        }
        if (existing.size > 1) reminderDao.deleteAll(existing.drop(1))
        val current = existing.firstOrNull()
        val offset = settingsRepository.settings.first().cardBillDaysBefore
        if (current != null && current.offsetDays == offset) {
            val due = current.triggerDate.plusDays(offset.toLong())
            if (due == CardBillDates.dueIn(YearMonth.from(due), dueDay)) return
        }
        val trigger = CardBillDates.nextDueOnOrAfter(today, dueDay).minusDays(offset.toLong())
        if (current == null) {
            reminderDao.insert(
                ReminderEntity(
                    documentId = documentId,
                    type = ReminderType.CARD_BILL,
                    offsetDays = offset,
                    triggerDate = trigger,
                    repeat = ReminderRepeat.MONTHLY,
                    message = null,
                    isEnabled = true,
                    lastFiredAt = null,
                ),
            )
        } else {
            reminderDao.update(
                current.copy(offsetDays = offset, triggerDate = trigger, repeat = ReminderRepeat.MONTHLY, lastFiredAt = null),
            )
        }
    }

    /**
     * After a CARD_BILL reminder fired for its due date: the trigger for the first later
     * due date whose trigger is after [today].
     */
    fun nextCardBillTrigger(triggerDate: LocalDate, offsetDays: Int, dueDay: Int, today: LocalDate): LocalDate {
        var due = CardBillDates.followingDue(triggerDate.plusDays(offsetDays.toLong()), dueDay)
        while (due.minusDays(offsetDays.toLong()) <= today) due = CardBillDates.followingDue(due, dueDay)
        return due.minusDays(offsetDays.toLong())
    }
}
