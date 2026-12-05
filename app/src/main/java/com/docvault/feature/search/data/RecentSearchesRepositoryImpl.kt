package com.docvault.feature.search.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.docvault.feature.search.domain.RecentSearchesRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/** Keeps recent queries as one newline-separated string preference (queries are single-line). */
@Singleton
class RecentSearchesRepositoryImpl @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) : RecentSearchesRepository {

    override val recent: Flow<List<String>> = dataStore.data.map { it.decode() }

    override suspend fun add(query: String) {
        val cleaned = query.replace('\n', ' ').trim()
        if (cleaned.isEmpty()) return
        dataStore.edit { prefs ->
            val updated = listOf(cleaned) + prefs.decode().filterNot { it.equals(cleaned, ignoreCase = true) }
            prefs[KEY] = updated.take(RecentSearchesRepository.MAX).joinToString(SEPARATOR)
        }
    }

    override suspend fun remove(query: String) {
        dataStore.edit { prefs -> prefs[KEY] = prefs.decode().filterNot { it == query }.joinToString(SEPARATOR) }
    }

    override suspend fun clear() {
        dataStore.edit { it.remove(KEY) }
    }

    private fun Preferences.decode(): List<String> =
        this[KEY].orEmpty().split(SEPARATOR).filter { it.isNotBlank() }

    private companion object {
        val KEY = stringPreferencesKey("recent_searches")
        const val SEPARATOR = "\n"
    }
}
