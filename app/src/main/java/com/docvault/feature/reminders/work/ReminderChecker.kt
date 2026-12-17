package com.docvault.feature.reminders.work

import android.content.Context
import com.docvault.R
import com.docvault.core.datastore.SettingsRepository
import com.docvault.core.notifications.NotificationHelper
import com.docvault.core.notifications.ReminderNotification
import com.docvault.core.util.DateFormatting
import com.docvault.feature.cards.domain.CardRepository
import com.docvault.feature.cards.ui.CardTexts
import com.docvault.feature.documents.domain.Document
import com.docvault.feature.documents.domain.DocumentRepository
import com.docvault.feature.documents.domain.ExpiryStatus
import com.docvault.feature.documents.ui.components.expiryText
import com.docvault.feature.money.domain.CardBillRepository
import com.docvault.feature.money.domain.DueStatus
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
    private val cardRepository: CardRepository,
    private val settingsRepository: SettingsRepository,
    private val cardBillRepository: CardBillRepository,
) {
    private val mutex = Mutex()

    /** Returns the number of notifications posted. */
    suspend fun check(today: LocalDate = LocalDate.now(), now: Instant = Instant.now()): Int = mutex.withLock {
        if (!notificationHelper.canPostReminders()) return@withLock 0
        val due = reminderRepository.getDue(today)
        if (due.isEmpty()) return@withLock 0

        val moneyOn = settingsRepository.settings.first().moneyEnabled
        val toPost = due.filterNot { moneyOn && it.type == ReminderType.CARD_BILL && isBillDone(it, today) }
        val notifications = toPost.groupBy { it.documentId }.mapNotNull { (documentId, reminders) ->
            documentRepository.getById(documentId)?.let { notificationFor(it, reminders, today) }
        }
        // With the app lock on, notifications name no documents (D41).
        val hideContent = securitySettings.settings.first().lockEnabled
        val posted = notificationHelper.postReminders(notifications, hideContent)
        // Mark only what was really shown (posting fails if notifications were just turned off).
        if (posted > 0 || notifications.isEmpty()) reminderRepository.markFired(due, now, today)
        posted
    }

    /**
     * Section 17 part D: the bill is paid already, or there was nothing to pay. Its reminder then
     * moves on to the next month without a notification. Only known while Money is on.
     */
    private suspend fun isBillDone(reminder: Reminder, today: LocalDate): Boolean {
        val bill = cardBillRepository.getBillDueOn(reminder.documentId, reminder.billDueDate, today) ?: return false
        return bill.statusOn(today).let { it == DueStatus.PAID || it == DueStatus.SKIPPED }
    }

    private suspend fun notificationFor(document: Document, reminders: List<Reminder>, today: LocalDate): ReminderNotification {
        val resources = context.resources
        val expiry = document.expiryDate
        val hasExpiryReminder = reminders.any { it.type == ReminderType.EXPIRY }
        val lines = buildList {
            if (hasExpiryReminder && expiry != null) add(resources.expiryText(expiry, ExpiryStatus.of(expiry, today)))
            // Section 13: "Bill due in 3 days" for the due date this reminder is for.
            reminders.filter { it.type == ReminderType.CARD_BILL }.forEach { reminder ->
                val due = reminder.billDueDate
                val days = java.time.temporal.ChronoUnit.DAYS.between(today, due).toInt()
                add(
                    when {
                        days == 0 -> resources.getString(R.string.card_bill_due_today)
                        days > 0 -> resources.getQuantityString(R.plurals.card_bill_due_in, days, days)
                        else -> resources.getString(R.string.card_bill_was_due, DateFormatting.format(due))
                    },
                )
            }
            reminders.filter { it.type == ReminderType.CUSTOM }.forEach { reminder ->
                add(reminder.message ?: resources.getString(R.string.reminder_custom))
            }
        }.distinct().ifEmpty { listOf(resources.getString(R.string.reminder_custom)) }
        // Section 14: "Passport · Riya". The name stays separate ("Riya's" breaks for some names and
        // languages). With the app lock on, no title and no name are shown (D41).
        val person = document.personId?.let { personRepository.getById(it) }
        // Section 13: a card is "HDFC Millennia (•• 4821)"; never more of the number.
        val card = cardRepository.observeCard(document.id).first()
        val documentTitle = card?.let { CardTexts.titleWithLast4(resources, document.title, it) } ?: document.title
        val title = person?.let { resources.getString(R.string.notification_title_with_person, documentTitle, it.name) }
            ?: documentTitle
        return ReminderNotification(
            documentId = document.id,
            title = title,
            lines = lines,
            offerRenewal = hasExpiryReminder && expiry != null,
        )
    }
}
