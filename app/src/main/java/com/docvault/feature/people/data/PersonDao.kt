package com.docvault.feature.people.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface PersonDao {

    @Query(
        """
        SELECT people.*, COUNT(documents.id) AS documentCount
        FROM people
        LEFT JOIN documents ON documents.personId = people.id
        GROUP BY people.id
        ORDER BY people.sortOrder, people.name
        """,
    )
    fun observeAllWithCounts(): Flow<List<PersonWithCount>>

    @Query("SELECT * FROM people WHERE id = :id")
    suspend fun getById(id: Long): PersonEntity?

    /** Every person in display order (backup). */
    @Query("SELECT * FROM people ORDER BY sortOrder, id")
    suspend fun getAll(): List<PersonEntity>

    /** Case-insensitive (column collation is NOCASE). */
    @Query("SELECT * FROM people WHERE name = :name LIMIT 1")
    suspend fun getByName(name: String): PersonEntity?

    /** Case-insensitive (column collation is NOCASE). */
    @Query("SELECT EXISTS(SELECT 1 FROM people WHERE name = :name AND id != :excludeId)")
    suspend fun isNameTaken(name: String, excludeId: Long = 0): Boolean

    @Query("SELECT COALESCE(MAX(sortOrder), -1) FROM people")
    suspend fun maxSortOrder(): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(person: PersonEntity): Long

    @Update
    suspend fun update(person: PersonEntity)

    /** Their documents stay, with no one set (`ON DELETE SET NULL`, D105). */
    @Query("DELETE FROM people WHERE id = :id")
    suspend fun deleteById(id: Long)

    /** Restore "Replace all data" (documents are deleted first). */
    @Query("DELETE FROM people")
    suspend fun deleteAll()

    @Query("UPDATE people SET sortOrder = :sortOrder WHERE id = :id")
    suspend fun updateSortOrder(id: Long, sortOrder: Int)

    /** Gives the people in [orderedIds] sortOrder 0, 1, 2, ... in one transaction. */
    @Transaction
    suspend fun reorder(orderedIds: List<Long>) {
        orderedIds.forEachIndexed { index, id -> updateSortOrder(id, index) }
    }
}
