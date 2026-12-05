package com.docvault.feature.documents.data

import com.docvault.feature.categories.data.toDomain
import com.docvault.feature.documents.domain.Attachment
import com.docvault.feature.documents.domain.Document
import com.docvault.feature.documents.domain.DocumentDetails
import com.docvault.feature.reminders.data.toDomain

fun DocumentEntity.toDomain(): Document = Document(
    id = id,
    title = title,
    categoryId = categoryId,
    provider = provider,
    referenceNumber = referenceNumber,
    issueDate = issueDate,
    expiryDate = expiryDate,
    amount = amount,
    currency = currency,
    notes = notes,
    isFavorite = isFavorite,
    createdAt = createdAt,
    updatedAt = updatedAt,
)

fun Document.toEntity(): DocumentEntity = DocumentEntity(
    id = id,
    title = title,
    categoryId = categoryId,
    provider = provider,
    referenceNumber = referenceNumber,
    issueDate = issueDate,
    expiryDate = expiryDate,
    amount = amount,
    currency = currency,
    notes = notes,
    isFavorite = isFavorite,
    createdAt = createdAt,
    updatedAt = updatedAt,
)

fun AttachmentEntity.toDomain(): Attachment = Attachment(
    id = id,
    documentId = documentId,
    displayName = displayName,
    mimeType = mimeType,
    storedPath = storedPath,
    sizeBytes = sizeBytes,
    pageCount = pageCount,
    createdAt = createdAt,
)

fun Attachment.toEntity(): AttachmentEntity = AttachmentEntity(
    id = id,
    documentId = documentId,
    displayName = displayName,
    mimeType = mimeType,
    storedPath = storedPath,
    sizeBytes = sizeBytes,
    pageCount = pageCount,
    createdAt = createdAt,
)

fun DocumentWithDetails.toDomain(): DocumentDetails = DocumentDetails(
    document = document.toDomain(),
    category = category?.toDomain(),
    attachments = attachments.sortedWith(compareBy({ it.createdAt }, { it.id })).map { it.toDomain() },
    reminders = reminders.sortedBy { it.triggerDate }.map { it.toDomain() },
)
