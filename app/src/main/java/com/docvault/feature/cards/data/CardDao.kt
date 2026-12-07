package com.docvault.feature.cards.data

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface CardDao {

    @Query("SELECT * FROM card_details WHERE documentId = :documentId")
    fun observeByDocument(documentId: Long): Flow<CardDetailsEntity?>

    @Query("SELECT * FROM card_details")
    fun observeAll(): Flow<List<CardDetailsEntity>>

    @Query("SELECT * FROM card_details WHERE documentId = :documentId")
    suspend fun getByDocument(documentId: Long): CardDetailsEntity?

    /** Every card (backup). */
    @Query("SELECT * FROM card_details ORDER BY documentId")
    suspend fun getAll(): List<CardDetailsEntity>

    @Upsert
    suspend fun upsert(card: CardDetailsEntity)

    @Query("DELETE FROM card_details WHERE documentId = :documentId")
    suspend fun deleteByDocument(documentId: Long)

    /** Documents whose card ends in one of [last4s] (search, section 13). */
    @Query("SELECT documentId FROM card_details WHERE last4 IN (:last4s)")
    fun observeDocumentIdsByLast4(last4s: List<String>): Flow<List<Long>>

    /** True if any card holds a sealed full number (longer than the 1-byte "lost" marker). */
    @Query("SELECT EXISTS(SELECT 1 FROM card_details WHERE numberSealed IS NOT NULL AND length(numberSealed) > 1)")
    suspend fun hasSealedNumbers(): Boolean

    /** Replaces every sealed number by [marker] (the card key was lost, D117). */
    @Query("UPDATE card_details SET numberSealed = :marker WHERE numberSealed IS NOT NULL AND length(numberSealed) > 1")
    suspend fun markSealedNumbersLost(marker: ByteArray)

    @Query("SELECT dueDay FROM card_details WHERE documentId = :documentId")
    suspend fun getDueDay(documentId: Long): Int?

    /** Credit cards with a due day (re-sync of bill reminders when the "days before" setting changes). */
    @Query("SELECT * FROM card_details WHERE dueDay IS NOT NULL")
    suspend fun getWithDueDay(): List<CardDetailsEntity>
}
