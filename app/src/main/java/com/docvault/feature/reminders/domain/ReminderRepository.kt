package com.docvault.feature.reminders.domain

import kotlinx.coroutines.flow.Flow
import java.time.Instant
import java.time.LocalDate

interface ReminderRepository {

    /** Reminders of one document, soonest first. */
    fun observeForDocument(documentId: Long): Flow<List<Reminder>>

    /**
     * Every reminder that still has a notification ahead (enabled or not), with its document,
     * soonest first. Fired one-time reminders are left out.
     */
    fun observeUpcoming(): Flow<List<UpcomingReminder>>

    /** Reminders due on the check of [today]: enabled, `triggerDate <= today`, not fired yet. */
    suspend fun getDue(today: LocalDate): List<Reminder>

    /** Inserts ([Reminder.id] == 0) or updates a reminder and returns its id. */
    suspend fun save(reminder: Reminder): Long

    /** Puts a just-deleted reminder back with its old id (undo). */
    suspend fun restore(reminder: Reminder)

    suspend fun setEnabled(id: Long, isEnabled: Boolean)

    suspend fun delete(reminder: Reminder)

    /**
     * Records that [reminders] notified at [firedAt]. Repeating ones move to their next
     * trigger date after [today]; one-time ones are done.
     */
    suspend fun markFired(reminders: List<Reminder>, firedAt: Instant, today: LocalDate)
}
