package com.docvault.feature.documents.domain

import com.docvault.feature.cards.domain.Card
import com.docvault.feature.categories.domain.Category
import com.docvault.feature.people.domain.Person
import com.docvault.feature.reminders.domain.Reminder

/** Everything the document detail screen needs. */
data class DocumentDetails(
    val document: Document,
    val category: Category?,
    val attachments: List<Attachment>,
    val reminders: List<Reminder>,
    /** The family member it belongs to (section 14); null = no one. */
    val person: Person? = null,
    /** The card details (section 13), for a document in the Cards category. */
    val card: Card? = null,
)
