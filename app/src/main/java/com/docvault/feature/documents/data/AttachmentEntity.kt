package com.docvault.feature.documents.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import java.time.Instant

@Entity(
    tableName = "attachments",
    foreignKeys = [
        ForeignKey(
            entity = DocumentEntity::class,
            parentColumns = ["id"],
            childColumns = ["documentId"],
            // Rows go with the document; files are removed by the repository (FileStore).
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("documentId")],
)
data class AttachmentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val documentId: Long,
    /** Original file name, shown to the user. */
    val displayName: String,
    val mimeType: String,
    /** Path relative to `filesDir/vault/` (never an external URI, D3). */
    val storedPath: String,
    val sizeBytes: Long,
    /** For PDFs; null for images or when unknown. */
    val pageCount: Int?,
    val createdAt: Instant,
    /**
     * Text read from the file on the device (section 12, D97), indexed by [AttachmentFtsEntity]
     * for search. null = not read yet (the text index job picks it up); "" = read, no text found
     * or the file couldn't be read. Not part of backups: it is read again after a restore.
     */
    val recognizedText: String? = null,
)
