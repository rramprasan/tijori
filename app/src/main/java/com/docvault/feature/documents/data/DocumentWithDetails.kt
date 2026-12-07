package com.docvault.feature.documents.data

import androidx.room.Embedded
import androidx.room.Relation
import com.docvault.feature.cards.data.CardDetailsEntity
import com.docvault.feature.categories.data.CategoryEntity
import com.docvault.feature.people.data.PersonEntity
import com.docvault.feature.reminders.data.ReminderEntity

/** A document with its category, family member, attachments, reminders and card, loaded in one transaction. */
data class DocumentWithDetails(
    @Embedded val document: DocumentEntity,
    @Relation(parentColumn = "categoryId", entityColumn = "id")
    val category: CategoryEntity?,
    @Relation(parentColumn = "id", entityColumn = "documentId")
    val attachments: List<AttachmentEntity>,
    @Relation(parentColumn = "id", entityColumn = "documentId")
    val reminders: List<ReminderEntity>,
    @Relation(parentColumn = "personId", entityColumn = "id")
    val person: PersonEntity?,
    /** Section 13: the card details of a document in the Cards category. */
    @Relation(parentColumn = "id", entityColumn = "documentId")
    val card: CardDetailsEntity?,
)
