package com.docvault.feature.security.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.docvault.feature.security.domain.LockTimeout
import com.docvault.feature.security.domain.SecuritySettings
import com.docvault.feature.security.domain.SecuritySettingsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SecuritySettingsRepositoryImpl @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) : SecuritySettingsRepository {

    override val settings: Flow<SecuritySettings> = dataStore.data
        .map { prefs ->
            SecuritySettings(
                lockEnabled = prefs[KEY_LOCK_ENABLED] == true,
                lockTimeout = LockTimeout.fromName(prefs[KEY_LOCK_TIMEOUT]),
                hideInRecents = prefs[KEY_HIDE_IN_RECENTS] == true,
            )
        }
        .distinctUntilChanged()

    override suspend fun setLockEnabled(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[KEY_LOCK_ENABLED] = enabled
            if (enabled) prefs[KEY_HIDE_IN_RECENTS] = true
        }
    }

    override suspend fun setLockTimeout(timeout: LockTimeout) {
        dataStore.edit { it[KEY_LOCK_TIMEOUT] = timeout.name }
    }

    override suspend fun setHideInRecents(hide: Boolean) {
        dataStore.edit { it[KEY_HIDE_IN_RECENTS] = hide }
    }

    private companion object {
        val KEY_LOCK_ENABLED = booleanPreferencesKey("app_lock_enabled")
        val KEY_LOCK_TIMEOUT = stringPreferencesKey("app_lock_timeout")
        val KEY_HIDE_IN_RECENTS = booleanPreferencesKey("hide_in_recents")
    }
}
