package com.docvault.feature.security.domain

import kotlinx.coroutines.flow.Flow

/** App lock settings, kept in DataStore. */
interface SecuritySettingsRepository {

    val settings: Flow<SecuritySettings>

    /** Turning the lock on also turns "Hide in recent apps" on (it can be switched off again). */
    suspend fun setLockEnabled(enabled: Boolean)

    suspend fun setLockTimeout(timeout: LockTimeout)

    suspend fun setHideInRecents(hide: Boolean)
}
