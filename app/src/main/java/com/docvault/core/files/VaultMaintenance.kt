package com.docvault.core.files

import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Background housekeeping started with the app:
 * - one-time encryption of vault files written before section 6 (until it has fully succeeded),
 * - removal of share copies the cleanup worker may have missed,
 * - removal of restore staging folders left by a restore that was killed (section 7),
 * - emptying `trash/`: files of deleted documents whose "Undo" ended with the process (section 8).
 */
@Singleton
class VaultMaintenance @Inject constructor(
    private val fileStore: FileStore,
    private val dataStore: DataStore<Preferences>,
) {
    fun start(scope: CoroutineScope) {
        scope.launch(Dispatchers.IO) {
            try {
                if (dataStore.data.first()[KEY_VAULT_ENCRYPTED] != true) {
                    val encrypted = fileStore.encryptLegacyFiles()
                    if (encrypted != null) {
                        dataStore.edit { it[KEY_VAULT_ENCRYPTED] = true }
                        Log.i(TAG, "Vault encryption done ($encrypted files encrypted)")
                    }
                }
                fileStore.deleteSharedCopies(ShareCleanupWorker.MAX_AGE_MILLIS)
                // A day old: never a restore that is still running.
                fileStore.deleteStaleRestoreStaging(STALE_RESTORE_MILLIS)
                // Skips documents whose "Undo" is still on screen in this process.
                fileStore.emptyAllTrash()
            } catch (e: Exception) {
                // Local log only (no crash reporting, D1); retried on the next start.
                Log.w(TAG, "Vault maintenance failed", e)
            }
        }
    }

    private companion object {
        const val TAG = "VaultMaintenance"
        val STALE_RESTORE_MILLIS: Long = java.util.concurrent.TimeUnit.DAYS.toMillis(1)
        val KEY_VAULT_ENCRYPTED = booleanPreferencesKey("vault_files_encrypted")
    }
}
