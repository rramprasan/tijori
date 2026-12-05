package com.docvault.feature.backup.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

/** Backup state in the app's DataStore (`app_prefs`, D28). */
@Singleton
class BackupPreferences @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) {
    val lastBackupAt: Flow<Instant?> = dataStore.data
        .map { prefs -> prefs[KEY_LAST_BACKUP_AT]?.let(Instant::ofEpochMilli) }
        .distinctUntilChanged()

    val reminderEnabled: Flow<Boolean> = dataStore.data
        .map { prefs -> prefs[KEY_REMINDER_ENABLED] == true }
        .distinctUntilChanged()

    suspend fun setLastBackupAt(instant: Instant) {
        dataStore.edit { it[KEY_LAST_BACKUP_AT] = instant.toEpochMilli() }
    }

    /** Turning it on starts the month from now, so it doesn't fire on the very next check. */
    suspend fun setReminderEnabled(enabled: Boolean, now: Instant = Instant.now()) {
        dataStore.edit { prefs ->
            prefs[KEY_REMINDER_ENABLED] = enabled
            if (enabled) prefs[KEY_REMINDER_LAST_AT] = now.toEpochMilli()
        }
    }

    suspend fun setReminderShownAt(instant: Instant) {
        dataStore.edit { it[KEY_REMINDER_LAST_AT] = instant.toEpochMilli() }
    }

    /** Snapshot for the monthly check. */
    suspend fun reminderState(): ReminderState {
        val prefs = dataStore.data.first()
        return ReminderState(
            enabled = prefs[KEY_REMINDER_ENABLED] == true,
            lastBackupAt = prefs[KEY_LAST_BACKUP_AT]?.let(Instant::ofEpochMilli),
            lastShownAt = prefs[KEY_REMINDER_LAST_AT]?.let(Instant::ofEpochMilli),
        )
    }

    data class ReminderState(val enabled: Boolean, val lastBackupAt: Instant?, val lastShownAt: Instant?)

    private companion object {
        val KEY_LAST_BACKUP_AT = longPreferencesKey("last_backup_at")
        val KEY_REMINDER_ENABLED = booleanPreferencesKey("backup_reminder_enabled")
        val KEY_REMINDER_LAST_AT = longPreferencesKey("backup_reminder_last_at")
    }
}
