package com.docvault.feature.documents.domain

import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** How close an expiry/due date is; drives badge colors (expired = red, ≤7 = orange, ≤30 = yellow). */
enum class ExpiryUrgency { EXPIRED, WITHIN_7_DAYS, WITHIN_30_DAYS, LATER }

/**
 * @property daysLeft days from today to the expiry date: 0 = today, negative = already expired.
 */
data class ExpiryStatus(val daysLeft: Long, val urgency: ExpiryUrgency) {

    companion object {
        /** Window of the Home "Expiring soon" list (anything already expired is included too). */
        const val SOON_DAYS = 30L
        private const val URGENT_DAYS = 7L

        fun of(expiryDate: LocalDate, today: LocalDate = LocalDate.now()): ExpiryStatus {
            val days = ChronoUnit.DAYS.between(today, expiryDate)
            val urgency = when {
                days < 0 -> ExpiryUrgency.EXPIRED
                days <= URGENT_DAYS -> ExpiryUrgency.WITHIN_7_DAYS
                days <= SOON_DAYS -> ExpiryUrgency.WITHIN_30_DAYS
                else -> ExpiryUrgency.LATER
            }
            return ExpiryStatus(days, urgency)
        }
    }
}

/** The document's expiry status, or null if it has no expiry/due date. */
fun Document.expiryStatus(today: LocalDate = LocalDate.now()): ExpiryStatus? =
    expiryDate?.let { ExpiryStatus.of(it, today) }
