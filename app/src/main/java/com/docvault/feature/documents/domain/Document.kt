package com.docvault.feature.documents.domain

import com.docvault.feature.categories.domain.Category
import java.time.Instant
import java.time.LocalDate

/**
 * A stored document's metadata. Files live in [Attachment]s.
 *
 * @property expiryDate expiry, warranty end, renewal or due date; drives reminders.
 * @property amount money in minor units (paise / cents), never floating point (D6).
 * @property createdAt set by the repository on first save.
 * @property updatedAt set by the repository on every save.
 * @property personId the family member it belongs to; null = no one / shared (section 14, D101).
 */
data class Document(
    val id: Long = 0,
    val title: String,
    val categoryId: Long = Category.OTHER_ID,
    val provider: String? = null,
    val referenceNumber: String? = null,
    val issueDate: LocalDate? = null,
    val expiryDate: LocalDate? = null,
    val amount: Long? = null,
    val currency: String? = null,
    val notes: String? = null,
    val isFavorite: Boolean = false,
    val createdAt: Instant = Instant.EPOCH,
    val updatedAt: Instant = Instant.EPOCH,
    val personId: Long? = null,
)
