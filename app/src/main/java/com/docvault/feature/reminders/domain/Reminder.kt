package com.docvault.feature.reminders.domain

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

enum class ReminderType {
    /**
     * Created automatically [Reminder.offsetDays] before the document's expiry/due date.
     * Offset 0 = on the day, negative = days after (D30).
     */
    EXPIRY,

    /** Added by the user for any date, with an optional message. */
    CUSTOM,

    /**
     * Credit card bill (section 13): [Reminder.offsetDays] before the card's next due date, monthly.
     * Kept in step with the card's due day like EXPIRY rows follow the expiry date.
     */
    CARD_BILL,
}

enum class ReminderRepeat { NONE, MONTHLY, YEARLY }

/**
 * A reminder for a document.
 *
 * @property offsetDays for [ReminderType.EXPIRY]: days before the expiry date (0 = on the day,
 *  -1 = the day after); null for CUSTOM.
 * @property triggerDate the day to notify (`expiryDate - offsetDays` for EXPIRY reminders).
 *  Repeating reminders move it forward after each notification.
 * @property lastFiredAt when a notification was last posted, to avoid double notifications.
 */
data class Reminder(
    val id: Long = 0,
    val documentId: Long,
    val type: ReminderType,
    val offsetDays: Int? = null,
    val triggerDate: LocalDate,
    val repeat: ReminderRepeat = ReminderRepeat.NONE,
    val message: String? = null,
    val isEnabled: Boolean = true,
    val lastFiredAt: Instant? = null,
) {
    /**
     * True once the reminder has notified for its current [triggerDate]. A repeating reminder
     * moves its trigger date past the day it fired, so it is "not fired" again for the next date.
     */
    fun hasFired(zone: ZoneId = ZoneId.systemDefault()): Boolean =
        lastFiredAt?.atZone(zone)?.toLocalDate()?.let { it >= triggerDate } == true

    /** For [ReminderType.CARD_BILL]: the bill's due date this reminder is for. */
    val billDueDate: LocalDate get() = triggerDate.plusDays((offsetDays ?: 0).toLong())

    /** Fired and never coming back: nothing left to do for it. */
    fun isFinished(zone: ZoneId = ZoneId.systemDefault()): Boolean =
        repeat == ReminderRepeat.NONE && hasFired(zone)

    /** Due on the daily check of [today]: enabled, trigger date reached, not fired yet. */
    fun isDue(today: LocalDate, zone: ZoneId = ZoneId.systemDefault()): Boolean =
        isEnabled && triggerDate <= today && !hasFired(zone)

    /**
     * The first trigger date after [today] for a repeating reminder, counted from the current
     * trigger date (so Jan 31 monthly gives Feb 28, Mar 31 ... while catching up); null for NONE.
     */
    fun nextTriggerAfter(today: LocalDate): LocalDate? {
        val step: (Long) -> LocalDate = when (repeat) {
            ReminderRepeat.NONE -> return null
            ReminderRepeat.MONTHLY -> { n -> triggerDate.plusMonths(n) }
            ReminderRepeat.YEARLY -> { n -> triggerDate.plusYears(n) }
        }
        var n = 1L
        while (step(n) <= today) n++
        return step(n)
    }
}
