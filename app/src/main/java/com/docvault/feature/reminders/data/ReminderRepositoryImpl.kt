package com.docvault.feature.reminders.data

import com.docvault.feature.cards.data.CardDao
import com.docvault.feature.reminders.domain.Reminder
import com.docvault.feature.reminders.domain.ReminderType
import com.docvault.feature.reminders.domain.ReminderRepository
import com.docvault.feature.reminders.domain.UpcomingReminder
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ReminderRepositoryImpl @Inject constructor(
    private val reminderDao: ReminderDao,
    private val cardDao: CardDao,
    private val scheduler: ReminderScheduler,
) : ReminderRepository {

    override fun observeForDocument(documentId: Long): Flow<List<Reminder>> =
        reminderDao.observeByDocument(documentId).map { rows -> rows.map(ReminderEntity::toDomain) }

    override fun observeUpcoming(): Flow<List<UpcomingReminder>> =
        reminderDao.observeAllWithDocument().map { rows ->
            val zone = ZoneId.systemDefault()
            rows.map { row ->
                UpcomingReminder(
                    reminder = row.reminder.toDomain(),
                    documentTitle = row.documentTitle,
                    documentExpiryDate = row.documentExpiryDate,
                    personId = row.documentPersonId,
                )
            }.filterNot { it.reminder.isFinished(zone) }
        }

    override suspend fun getDue(today: LocalDate): List<Reminder> {
        val zone = ZoneId.systemDefault()
        return reminderDao.getEnabledOnOrBefore(today)
            .map(ReminderEntity::toDomain)
            .filter { it.isDue(today, zone) }
    }

    override suspend fun save(reminder: Reminder): Long {
        val cleaned = reminder.copy(message = reminder.message?.trim()?.takeIf { it.isNotEmpty() })
        return if (cleaned.id == 0L) {
            reminderDao.insert(cleaned.toEntity())
        } else {
            reminderDao.update(cleaned.toEntity())
            cleaned.id
        }
    }

    override suspend fun restore(reminder: Reminder) {
        // Fails quietly if the document went away meanwhile (foreign key) or the row is back already.
        runCatching { reminderDao.insert(reminder.toEntity()) }
    }

    override suspend fun setEnabled(id: Long, isEnabled: Boolean) {
        reminderDao.setEnabled(id, isEnabled)
    }

    override suspend fun delete(reminder: Reminder) {
        reminderDao.delete(reminder.toEntity())
    }

    override suspend fun markFired(reminders: List<Reminder>, firedAt: Instant, today: LocalDate) {
        if (reminders.isEmpty()) return
        reminderDao.setAllFired(
            nextTriggerDates = reminders.associate { it.id to nextTrigger(it, today) },
            firedAt = firedAt,
        )
    }

    /**
     * Credit card bills (section 13) follow the card's due day, so "last day of month" and the
     * 29th–31st never drift; everything else steps by its repeat.
     */
    private suspend fun nextTrigger(reminder: Reminder, today: LocalDate): LocalDate {
        if (reminder.type == ReminderType.CARD_BILL) {
            val dueDay = cardDao.getDueDay(reminder.documentId)
            val offset = reminder.offsetDays
            if (dueDay != null && offset != null) {
                return scheduler.nextCardBillTrigger(reminder.triggerDate, offset, dueDay, today)
            }
        }
        return reminder.nextTriggerAfter(today) ?: reminder.triggerDate
    }
}
