package com.docvault.feature.documents.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

@Dao
interface DocumentDao {

    @Query("SELECT * FROM documents ORDER BY updatedAt DESC")
    fun observeAll(): Flow<List<DocumentEntity>>

    @Query("SELECT * FROM documents WHERE categoryId = :categoryId ORDER BY updatedAt DESC")
    fun observeByCategory(categoryId: Long): Flow<List<DocumentEntity>>

    @Query("SELECT * FROM documents WHERE isFavorite = 1 ORDER BY updatedAt DESC")
    fun observeFavorites(): Flow<List<DocumentEntity>>

    @Query("SELECT * FROM documents ORDER BY updatedAt DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<DocumentEntity>>

    /** Documents whose expiry/due date is in `[from, to]` (inclusive), soonest first. */
    @Query(
        """
        SELECT * FROM documents
        WHERE expiryDate IS NOT NULL AND expiryDate BETWEEN :from AND :to
        ORDER BY expiryDate ASC, title COLLATE NOCASE ASC
        """,
    )
    fun observeExpiringBetween(from: LocalDate, to: LocalDate): Flow<List<DocumentEntity>>

    @Transaction
    @Query("SELECT * FROM documents WHERE id = :id")
    fun observeWithDetails(id: Long): Flow<DocumentWithDetails?>

    /**
     * Documents whose own fields match, or with a file whose read text matches (section 12).
     * [ftsQuery] must already be a valid FTS4 MATCH expression (see DocumentRepositoryImpl).
     */
    @Query(
        """
        SELECT * FROM documents
        WHERE id IN (SELECT rowid FROM documents_fts WHERE documents_fts MATCH :ftsQuery)
           OR id IN (
               SELECT attachments.documentId FROM attachments
               JOIN attachments_fts ON attachments.id = attachments_fts.rowid
               WHERE attachments_fts MATCH :ftsQuery
           )
        ORDER BY updatedAt DESC
        """,
    )
    fun search(ftsQuery: String): Flow<List<DocumentEntity>>

    /** The read text of every file matching [ftsQuery], with its document, first file first (search excerpts). */
    @Query(
        """
        SELECT attachments.documentId AS documentId, attachments.recognizedText AS text FROM attachments
        JOIN attachments_fts ON attachments.id = attachments_fts.rowid
        WHERE attachments_fts MATCH :ftsQuery
        ORDER BY attachments.id
        """,
    )
    fun searchFileText(ftsQuery: String): Flow<List<FileTextMatch>>

    @Query("SELECT * FROM documents WHERE id = :id")
    suspend fun getById(id: Long): DocumentEntity?

    @Query("SELECT COUNT(*) FROM documents")
    fun observeCount(): Flow<Int>

    /** Every document (backup). */
    @Query("SELECT * FROM documents ORDER BY id")
    suspend fun getAll(): List<DocumentEntity>

    @Query("SELECT id FROM documents")
    suspend fun getAllIds(): List<Long>

    /**
     * Deletes every document (restore "Replace all data"); attachments and reminders go by
     * ON DELETE CASCADE. Ids are AUTOINCREMENT, so new documents never reuse the old ids.
     */
    @Query("DELETE FROM documents")
    suspend fun deleteAll()

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(document: DocumentEntity): Long

    @Update
    suspend fun update(document: DocumentEntity)

    @Query("UPDATE documents SET isFavorite = :isFavorite WHERE id = :id")
    suspend fun setFavorite(id: Long, isFavorite: Boolean)

    /** Attachment and reminder rows are removed by ON DELETE CASCADE. */
    @Query("DELETE FROM documents WHERE id = :id")
    suspend fun deleteById(id: Long)
}

/** Query result: the read text of one file and its document (search, section 12). */
data class FileTextMatch(
    val documentId: Long,
    val text: String?,
)
