package com.docvault.feature.documents.domain

import android.net.Uri
import com.docvault.core.files.PdfPageRenderer
import com.docvault.core.files.PendingFile
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

/** Result of [DocumentRepository.deleteWithUndo]. */
data class DeleteResult(val documentId: Long, val title: String, val undoable: Boolean)

interface DocumentRepository {

    /** All documents, most recently updated first. */
    fun observeAll(): Flow<List<Document>>

    fun observeByCategory(categoryId: Long): Flow<List<Document>>

    fun observeFavorites(): Flow<List<Document>>

    /** The [limit] most recently updated documents. */
    fun observeRecent(limit: Int = 10): Flow<List<Document>>

    /** Documents with an expiry/due date in `[from, to]` (inclusive), soonest first. */
    fun observeExpiringBetween(from: LocalDate, to: LocalDate): Flow<List<Document>>

    /** The document with category, attachments and reminders; emits null once it is deleted. */
    fun observeDetails(id: Long): Flow<DocumentDetails?>

    /**
     * Full-text search over title, provider, reference number, notes and the files' read text.
     * Every word must match, as a prefix ("ins pol" finds "Insurance policy"). A word that starts
     * a family member's name matches their documents (section 14).
     * A blank query emits an empty list.
     */
    fun search(query: String): Flow<List<Document>>

    /**
     * For documents found by [search] through the text of a file (section 12): document id → that
     * file's text, so results can show where the words were found.
     */
    fun searchFileText(query: String): Flow<Map<Long, String>>

    fun observeCount(): Flow<Int>

    suspend fun getById(id: Long): Document?

    /**
     * Inserts ([Document.id] == 0) or updates a document and returns its id.
     * Sets createdAt/updatedAt; the title must not be blank. When the expiry date is new, changed
     * or cleared, the automatic EXPIRY reminders are created, moved or deleted in the same transaction.
     */
    suspend fun save(document: Document): Long

    suspend fun setFavorite(id: Long, isFavorite: Boolean)

    /** Deletes the document, its attachment/reminder rows and its files. */
    suspend fun delete(id: Long)

    /**
     * Deletes the document's rows right away but keeps its files and a copy of the rows aside,
     * so [undoDelete] can bring everything back (section 8). Call [finishDelete] once Undo is
     * no longer offered. Returns null if the document doesn't exist; [DeleteResult.undoable] is
     * false when the files couldn't be set aside (they are then deleted for good).
     */
    suspend fun deleteWithUndo(id: Long): DeleteResult?

    /** Restores a document removed by [deleteWithUndo] with the same id, files and reminders. */
    suspend fun undoDelete(id: Long): Boolean

    /** Makes a [deleteWithUndo] final (deletes the set-aside files). */
    suspend fun finishDelete(id: Long)

    fun observeAttachments(documentId: Long): Flow<List<Attachment>>

    /** The first attachment of every document that has one, keyed by document id (list thumbnails). */
    fun observeCoverAttachments(): Flow<Map<Long, Attachment>>

    /** Records an attachment whose file is already stored (by FileStore) and returns its id. */
    suspend fun addAttachment(attachment: Attachment): Long

    /** Deletes the attachment row and its file. */
    suspend fun deleteAttachment(attachment: Attachment)

    suspend fun getAttachment(id: Long): Attachment?

    /**
     * Copies each file (picker / share URI) into the vault and records it as an attachment of
     * [documentId]. Files that are unsupported, too large or unreadable are reported, not thrown.
     */
    suspend fun importAttachments(documentId: Long, sources: List<Uri>): AttachmentImportResult

    /**
     * Moves staged [files] into the vault as attachments of [documentId]. The caller removes
     * them from the pending list afterwards.
     */
    suspend fun attachPendingFiles(documentId: Long, files: List<PendingFile>): AttachmentImportResult

    /** Combines staged [images] into one PDF attachment named [displayName]. */
    suspend fun attachImagesAsPdf(documentId: Long, images: List<PendingFile>, displayName: String): AttachmentImportResult

    /**
     * A `content://` URI for share / "Open with"; grant read permission when sending it. Points
     * at a temporary decrypted copy (removed about an hour later). Throws if the file can't be read.
     */
    suspend fun shareableUri(attachment: Attachment): Uri

    /** Opens a PDF attachment for viewing; the caller must close it. Throws if it can't be opened. */
    suspend fun openPdf(attachment: Attachment): PdfPageRenderer
}
