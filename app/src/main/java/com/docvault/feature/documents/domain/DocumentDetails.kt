package com.docvault.feature.documents.domain

import com.docvault.feature.categories.domain.Category
import com.docvault.feature.reminders.domain.Reminder

/** Everything the document detail screen needs. */
data class DocumentDetails(
    val document: Document,
    val category: Category?,
    val attachments: List<Attachment>,
    val reminders: List<Reminder>,
)
