package com.docvault.feature.reminders.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.docvault.feature.reminders.domain.ReminderType
import kotlinx.coroutines.flow.Flow
import java.time.Instant
import java.time.LocalDate

@Dao
interface ReminderDao {

    @Query("SELECT * FROM reminders WHERE documentId = :documentId ORDER BY triggerDate, id")
    fun observeByDocument(documentId: Long): Flow<List<ReminderEntity>>

    /** All reminders with their document's title, expiry date and family member, soonest first. */
    @Query(
        """
        SELECT reminders.*, documents.title AS documentTitle, documents.expiryDate AS documentExpiryDate,
            documents.personId AS documentPersonId
        FROM reminders
        JOIN documents ON documents.id = reminders.documentId
        ORDER BY reminders.triggerDate, documents.title COLLATE NOCASE, reminders.id
        """,
    )
    fun observeAllWithDocument(): Flow<List<ReminderWithDocument>>

    /** Enabled reminders with `triggerDate <= date`; the caller drops those already fired. */
    @Query("SELECT * FROM reminders WHERE isEnabled = 1 AND triggerDate <= :date ORDER BY triggerDate, id")
    suspend fun getEnabledOnOrBefore(date: LocalDate): List<ReminderEntity>

    /** Every reminder (backup). */
    @Query("SELECT * FROM reminders ORDER BY id")
    suspend fun getAll(): List<ReminderEntity>

    @Query("SELECT * FROM reminders WHERE documentId = :documentId AND type = :type")
    suspend fun getByDocumentAndType(documentId: Long, type: ReminderType): List<ReminderEntity>

    @Query("SELECT * FROM reminders WHERE documentId = :documentId")
    suspend fun getByDocument(documentId: Long): List<ReminderEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(reminder: ReminderEntity): Long

    @Update
    suspend fun update(reminder: ReminderEntity)

    @Query("UPDATE reminders SET isEnabled = :isEnabled WHERE id = :id")
    suspend fun setEnabled(id: Long, isEnabled: Boolean)

    @Query("UPDATE reminders SET lastFiredAt = :firedAt, triggerDate = :triggerDate WHERE id = :id")
    suspend fun setFired(id: Long, firedAt: Instant, triggerDate: LocalDate)

    /** Applies several [setFired] updates in one transaction (id to next trigger date). */
    @Transaction
    suspend fun setAllFired(nextTriggerDates: Map<Long, LocalDate>, firedAt: Instant) {
        nextTriggerDates.forEach { (id, triggerDate) -> setFired(id, firedAt, triggerDate) }
    }

    @Delete
    suspend fun delete(reminder: ReminderEntity)

    @Delete
    suspend fun deleteAll(reminders: List<ReminderEntity>)
}
