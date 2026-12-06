package com.docvault.feature.documents.data

import androidx.room.Entity
import androidx.room.Fts4
import androidx.room.FtsOptions

/**
 * External-content FTS4 index over the text read from each attachment ([AttachmentEntity.recognizedText],
 * section 12, D97). Room's triggers keep it in sync; its `rowid` equals `attachments.id`.
 * Same tokenizer as `documents_fts`, so the same query matches both.
 */
@Fts4(contentEntity = AttachmentEntity::class, tokenizer = FtsOptions.TOKENIZER_UNICODE61)
@Entity(tableName = "attachments_fts")
data class AttachmentFtsEntity(
    val recognizedText: String?,
)
