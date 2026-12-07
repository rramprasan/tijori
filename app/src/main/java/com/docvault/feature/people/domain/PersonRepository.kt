package com.docvault.feature.people.domain

import kotlinx.coroutines.flow.Flow

interface PersonRepository {

    /** All family members in display order, each with its [Person.documentCount]. */
    fun observeAll(): Flow<List<Person>>

    suspend fun getById(id: Long): Person?

    /**
     * Adds a family member at the end of the list and returns their id.
     * @throws PersonNameTakenException if the name is already used.
     */
    suspend fun add(name: String, colorHex: String): Long

    /**
     * Renames / recolors a family member.
     * @throws PersonNameTakenException if the new name is already used by someone else.
     */
    suspend fun update(person: Person)

    /** Deletes a family member; their documents stay, with no one set (D105). */
    suspend fun delete(id: Long)

    /** Saves a new display order: the people in [orderedIds] get sortOrder 0, 1, 2, ... */
    suspend fun reorder(orderedIds: List<Long>)
}
