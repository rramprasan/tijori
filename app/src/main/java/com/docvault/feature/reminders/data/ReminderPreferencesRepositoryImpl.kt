package com.docvault.feature.reminders.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import com.docvault.feature.reminders.domain.ReminderPreferencesRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ReminderPreferencesRepositoryImpl @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) : ReminderPreferencesRepository {

    override val notificationPermissionAsked: Flow<Boolean> =
        dataStore.data.map { it[KEY_PERMISSION_ASKED] == true }

    override suspend fun setNotificationPermissionAsked() {
        dataStore.edit { it[KEY_PERMISSION_ASKED] = true }
    }

    private companion object {
        val KEY_PERMISSION_ASKED = booleanPreferencesKey("notification_permission_asked")
    }
}
