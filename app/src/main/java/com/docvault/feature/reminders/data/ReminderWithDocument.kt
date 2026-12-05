package com.docvault.feature.reminders.data

import androidx.room.Embedded
import java.time.LocalDate

/** Row of [ReminderDao.observeAllWithDocument]: a reminder plus its document's title and expiry date. */
data class ReminderWithDocument(
    @Embedded val reminder: ReminderEntity,
    val documentTitle: String,
    val documentExpiryDate: LocalDate?,
)
