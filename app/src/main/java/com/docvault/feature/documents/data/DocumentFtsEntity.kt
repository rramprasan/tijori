package com.docvault.feature.documents.data

import androidx.room.Entity
import androidx.room.Fts4
import androidx.room.FtsOptions

/**
 * External-content FTS4 index over [DocumentEntity]. Room creates triggers that keep it in sync,
 * and its `rowid` equals `documents.id`.
 *
 * unicode61 folds case for non-ASCII letters too (the default "simple" tokenizer only folds ASCII).
 */
@Fts4(contentEntity = DocumentEntity::class, tokenizer = FtsOptions.TOKENIZER_UNICODE61)
@Entity(tableName = "documents_fts")
data class DocumentFtsEntity(
    val title: String,
    val provider: String?,
    val referenceNumber: String?,
    val notes: String?,
)
