package com.docvault.feature.categories.domain

import kotlinx.coroutines.flow.Flow

interface CategoryRepository {

    /**
     * All categories in display order, each with its [Category.documentCount]. The app's own Loans
     * category is left out while it has no documents: the loan screens come with section 17 part C
     * session 2, and until then nothing about loans shows.
     */
    fun observeAll(): Flow<List<Category>>

    suspend fun getById(id: Long): Category?

    /**
     * Adds a user category at the end of the list and returns its id.
     * @throws CategoryNameTakenException if the name is already used.
     */
    suspend fun add(name: String, iconKey: String, colorHex: String): Long

    /**
     * Renames / restyles / reorders a category.
     * @throws CategoryNameTakenException if the new name is already used by another category.
     */
    suspend fun update(category: Category)

    /**
     * Deletes a user category. Its documents move to "Other" ([Category.OTHER_ID]).
     * @throws DefaultCategoryDeletionException for seeded categories, and for one with loans in it.
     */
    suspend fun delete(category: Category)

    /** Saves a new display order: the categories in [orderedIds] get sortOrder 0, 1, 2, ... */
    suspend fun reorder(orderedIds: List<Long>)
}
