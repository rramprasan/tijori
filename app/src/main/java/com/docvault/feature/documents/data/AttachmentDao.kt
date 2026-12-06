package com.docvault.feature.documents.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface AttachmentDao {

    @Query("SELECT * FROM attachments WHERE documentId = :documentId ORDER BY createdAt, id")
    fun observeByDocument(documentId: Long): Flow<List<AttachmentEntity>>

    @Query("SELECT * FROM attachments WHERE documentId = :documentId ORDER BY createdAt, id")
    suspend fun getByDocument(documentId: Long): List<AttachmentEntity>

    /** The first attachment (lowest id) of every document, used as its thumbnail in lists. */
    @Query("SELECT * FROM attachments WHERE id IN (SELECT MIN(id) FROM attachments GROUP BY documentId)")
    fun observeFirstPerDocument(): Flow<List<AttachmentEntity>>

    @Query("SELECT * FROM attachments WHERE id = :id")
    suspend fun getById(id: Long): AttachmentEntity?

    /** Every attachment (backup). */
    @Query("SELECT * FROM attachments ORDER BY id")
    suspend fun getAll(): List<AttachmentEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(attachment: AttachmentEntity): Long

    /** Attachments whose text hasn't been read yet (section 12), oldest first. */
    @Query("SELECT * FROM attachments WHERE recognizedText IS NULL ORDER BY id LIMIT :limit")
    suspend fun getWithoutText(limit: Int): List<AttachmentEntity>

    /** Number of attachments still waiting for their text to be read. */
    @Query("SELECT COUNT(*) FROM attachments WHERE recognizedText IS NULL")
    fun observeWithoutTextCount(): Flow<Int>

    /** Stores the text read from attachment [id] ("" = nothing found); a deleted row is simply not updated. */
    @Query("UPDATE attachments SET recognizedText = :text WHERE id = :id")
    suspend fun setRecognizedText(id: Long, text: String)

    @Delete
    suspend fun delete(attachment: AttachmentEntity)
}
