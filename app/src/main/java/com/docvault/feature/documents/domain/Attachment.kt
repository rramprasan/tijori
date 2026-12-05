package com.docvault.feature.documents.domain

import java.time.Instant

/**
 * A file belonging to a [Document], stored in app-private storage.
 *
 * @property storedPath path relative to `filesDir/vault/`; resolve it with FileStore (section 3).
 */
data class Attachment(
    val id: Long = 0,
    val documentId: Long,
    val displayName: String,
    val mimeType: String,
    val storedPath: String,
    val sizeBytes: Long,
    val pageCount: Int? = null,
    val createdAt: Instant = Instant.EPOCH,
)
