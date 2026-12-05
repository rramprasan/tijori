package com.docvault.feature.reminders.domain

import kotlinx.coroutines.flow.Flow

/** Small reminder-related flags kept in DataStore. */
interface ReminderPreferencesRepository {

    /** True once the app has asked for POST_NOTIFICATIONS on its own (it only does so once). */
    val notificationPermissionAsked: Flow<Boolean>

    suspend fun setNotificationPermissionAsked()
}
