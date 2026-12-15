package com.docvault.feature.categories.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface CategoryDao {

    @Query(
        """
        SELECT categories.*, COUNT(documents.id) AS documentCount
        FROM categories
        LEFT JOIN documents ON documents.categoryId = categories.id
        GROUP BY categories.id
        ORDER BY categories.sortOrder, categories.name
        """,
    )
    fun observeAllWithCounts(): Flow<List<CategoryWithCount>>

    @Query("SELECT * FROM categories WHERE id = :id")
    suspend fun getById(id: Long): CategoryEntity?

    /** Every category in display order (backup). */
    @Query("SELECT * FROM categories ORDER BY sortOrder, id")
    suspend fun getAll(): List<CategoryEntity>

    /** The category the app depends on for [systemKey] (e.g. "cards", section 13). */
    @Query("SELECT * FROM categories WHERE systemKey = :systemKey LIMIT 1")
    suspend fun getBySystemKey(systemKey: String): CategoryEntity?

    /** Case-insensitive (column collation is NOCASE). */
    @Query("SELECT * FROM categories WHERE name = :name LIMIT 1")
    suspend fun getByName(name: String): CategoryEntity?

    /**
     * Removes all user-created categories (restore "Replace all data"; documents must be gone first).
     * One that became the Loans category stays: the restore gives it the backup's look.
     */
    @Query("DELETE FROM categories WHERE isDefault = 0 AND systemKey IS NULL")
    suspend fun deleteCustom()

    /** Case-insensitive (column collation is NOCASE). */
    @Query("SELECT EXISTS(SELECT 1 FROM categories WHERE name = :name AND id != :excludeId)")
    suspend fun isNameTaken(name: String, excludeId: Long = 0): Boolean

    @Query("SELECT EXISTS(SELECT 1 FROM documents WHERE categoryId = :id)")
    suspend fun hasDocuments(id: Long): Boolean

    @Query("SELECT EXISTS(SELECT 1 FROM documents JOIN loan_details ON loan_details.documentId = documents.id WHERE documents.categoryId = :id)")
    suspend fun hasLoans(id: Long): Boolean

    @Query("SELECT COALESCE(MAX(sortOrder), -1) FROM categories")
    suspend fun maxSortOrder(): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(category: CategoryEntity): Long

    @Update
    suspend fun update(category: CategoryEntity)

    @Delete
    suspend fun delete(category: CategoryEntity)

    @Query("UPDATE categories SET sortOrder = :sortOrder WHERE id = :id")
    suspend fun updateSortOrder(id: Long, sortOrder: Int)

    /** Gives the categories in [orderedIds] sortOrder 0, 1, 2, ... in one transaction. */
    @Transaction
    suspend fun reorder(orderedIds: List<Long>) {
        orderedIds.forEachIndexed { index, id -> updateSortOrder(id, index) }
    }
}
