package com.docvault.feature.reminders.work

import android.content.Context
import com.docvault.R
import com.docvault.core.notifications.NotificationHelper
import com.docvault.core.notifications.ReminderNotification
import com.docvault.feature.documents.domain.Document
import com.docvault.feature.documents.domain.DocumentRepository
import com.docvault.feature.documents.domain.ExpiryStatus
import com.docvault.feature.documents.ui.components.expiryText
import com.docvault.feature.people.domain.PersonRepository
import com.docvault.feature.reminders.domain.Reminder
import com.docvault.feature.reminders.domain.ReminderRepository
import com.docvault.feature.reminders.domain.ReminderType
import com.docvault.feature.security.domain.SecuritySettingsRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Instant
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The daily reminder check (run by [ReminderWorker]):
 * 1. take the enabled reminders with `triggerDate <= today` that have not fired for that date;
 * 2. post one notification per document, saying what is due *now* ("Expires in 3 days"), so a
 *    late check (phone off for a week) still shows the right text and never a pile of old ones;
 * 3. set `lastFiredAt`; repeating reminders move to their next date.
 *
 * When notifications are off nothing is marked, so the reminders fire once they are turned on.
 * A mutex keeps the daily run and "Run reminder check now" from posting the same reminder twice.
 */
@Singleton
class ReminderChecker @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val reminderRepository: ReminderRepository,
    private val documentRepository: DocumentRepository,
    private val notificationHelper: NotificationHelper,
    private val securitySettings: SecuritySettingsRepository,
    private val personRepository: PersonRepository,
) {
    private val mutex = Mutex()

    /** Returns the number of notifications posted. */
    suspend fun check(today: LocalDate = LocalDate.now(), now: Instant = Instant.now()): Int = mutex.withLock {
        if (!notificationHelper.canPostReminders()) return@withLock 0
        val due = reminderRepository.getDue(today)
        if (due.isEmpty()) return@withLock 0

        val notifications = due.groupBy { it.documentId }.mapNotNull { (documentId, reminders) ->
            documentRepository.getById(documentId)?.let { notificationFor(it, reminders, today) }
        }
        // With the app lock on, notifications name no documents (D41).
        val hideContent = securitySettings.settings.first().lockEnabled
        val posted = notificationHelper.postReminders(notifications, hideContent)
        // Mark only what was really shown (posting fails if notifications were just turned off).
        if (posted > 0 || notifications.isEmpty()) reminderRepository.markFired(due, now, today)
        posted
    }

    private suspend fun notificationFor(document: Document, reminders: List<Reminder>, today: LocalDate): ReminderNotification {
        val resources = context.resources
        val expiry = document.expiryDate
        val hasExpiryReminder = reminders.any { it.type == ReminderType.EXPIRY }
        val lines = buildList {
            if (hasExpiryReminder && expiry != null) add(resources.expiryText(expiry, ExpiryStatus.of(expiry, today)))
            reminders.filter { it.type == ReminderType.CUSTOM }.forEach { reminder ->
                add(reminder.message ?: resources.getString(R.string.reminder_custom))
            }
        }.distinct().ifEmpty { listOf(resources.getString(R.string.reminder_custom)) }
        // Section 14: "Passport · Riya". The name stays separate ("Riya's" breaks for some names and
        // languages). With the app lock on, no title and no name are shown (D41).
        val person = document.personId?.let { personRepository.getById(it) }
        val title = person?.let { resources.getString(R.string.notification_title_with_person, document.title, it.name) }
            ?: document.title
        return ReminderNotification(
            documentId = document.id,
            title = title,
            lines = lines,
            offerRenewal = hasExpiryReminder && expiry != null,
        )
    }
}
