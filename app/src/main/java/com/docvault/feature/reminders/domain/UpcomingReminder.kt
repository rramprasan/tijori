package com.docvault.feature.reminders.domain

import java.time.LocalDate

/** A reminder with the bits of its document the Reminders tab shows. */
data class UpcomingReminder(
    val reminder: Reminder,
    val documentTitle: String,
    val documentExpiryDate: LocalDate?,
)
