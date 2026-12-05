package com.docvault.feature.search.domain

import kotlinx.coroutines.flow.Flow

/** The last few search queries, newest first. Stored on the device only (DataStore). */
interface RecentSearchesRepository {

    val recent: Flow<List<String>>

    /** Moves [query] to the top (case-insensitive de-duplication) and keeps at most [MAX] entries. */
    suspend fun add(query: String)

    suspend fun remove(query: String)

    suspend fun clear()

    companion object {
        const val MAX = 10
    }
}
