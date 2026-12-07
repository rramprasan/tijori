package com.docvault.feature.reminders.domain

import java.time.LocalTime

/**
 * Reminder defaults. The days before and the time of day are user settings since section 8
 * (`AppSettings.reminderDaysBefore` / `reminderTime`); these are the values for a new install.
 */
object ReminderDefaults {

    /** Choices offered in Settings for "remind me before" (days before the expiry/due date). */
    val AVAILABLE_DAYS_BEFORE: List<Int> = listOf(60, 30, 14, 7, 3, 1)

    /** Default days before the expiry/due date for the automatic reminders. */
    val DAYS_BEFORE: List<Int> = listOf(30, 7, 1)

    /** "Expires today" (0) and "Expired yesterday" (-1) are always added (D30). */
    const val ON_THE_DAY = 0
    const val DAY_AFTER = -1

    /** Credit card bill reminder (section 13): days before the due date, and the choices in Settings. */
    const val CARD_BILL_DAYS_BEFORE = 3
    val CARD_BILL_DAYS_CHOICES: List<Int> = listOf(3, 5, 7)

    /** Default time of day for the daily reminder check. */
    val CHECK_TIME: LocalTime = LocalTime.of(9, 0)

    /** All EXPIRY reminder offsets a document with an expiry date gets, for the chosen [daysBefore]. */
    fun expiryOffsets(daysBefore: Collection<Int>): List<Int> =
        (daysBefore.sortedDescending() + ON_THE_DAY + DAY_AFTER).distinct()
}
