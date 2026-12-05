package com.docvault

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.docvault.core.datastore.AppSettings
import com.docvault.core.datastore.SettingsRepository
import com.docvault.core.files.FileImportException
import com.docvault.core.notifications.NotificationHelper
import com.docvault.core.notifications.NotificationTarget
import com.docvault.feature.documents.domain.PendingFilesRepository
import com.docvault.feature.security.data.AppLockManager
import com.docvault.feature.security.data.LockState
import com.docvault.feature.security.domain.SecuritySettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Files another app shared into DocVault, after copying them into staging.
 * @property stagedIds ids of the staged [com.docvault.core.files.PendingFile]s, handed to Add Document.
 */
data class ShareResult(val stagedIds: List<String>, val failures: List<FileImportException>)

/**
 * Activity-level state: incoming "Share to Tijori" files, tapped notifications, staging cleanup,
 * the app lock (section 6), theme and onboarding (section 8).
 */
@HiltViewModel
class MainViewModel @Inject constructor(
    private val pendingFilesRepository: PendingFilesRepository,
    private val notificationHelper: NotificationHelper,
    private val appLockManager: AppLockManager,
    private val securitySettings: SecuritySettingsRepository,
    private val settingsRepository: SettingsRepository,
) : ViewModel() {

    val lockState: StateFlow<LockState> = appLockManager.state

    /** Theme settings; null until read (the activity draws nothing meanwhile, so no flash). */
    val appSettings: StateFlow<AppSettings?> = settingsRepository.settings
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** Null until read; false = show the first-launch introduction. */
    val onboardingCompleted: StateFlow<Boolean?> = settingsRepository.onboardingCompleted
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /**
     * Null until read; true = the opening moment (section 11, D1) is due: the first launch after
     * an install or update (D70). Call [onOpeningPlayed] when it starts.
     */
    val openingDue: StateFlow<Boolean?> = settingsRepository.openingPlayedVersion
        .map { it != BuildConfig.VERSION_CODE }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** `FLAG_SECURE`: hide content in recent apps and block screenshots. */
    val hideInRecents: Flow<Boolean> = securitySettings.settings.map { it.hideInRecents }.distinctUntilChanged()

    private val _shareResults = Channel<ShareResult>(Channel.BUFFERED)
    val shareResults: Flow<ShareResult> = _shareResults.receiveAsFlow()

    private val _notificationTargets = Channel<NotificationTarget>(Channel.BUFFERED)
    val notificationTargets: Flow<NotificationTarget> = _notificationTargets.receiveAsFlow()

    init {
        viewModelScope.launch { pendingFilesRepository.cleanUpStale() }
    }

    /** Copies shared files right away: the sender's read grant ends with this activity. */
    fun onFilesShared(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val result = pendingFilesRepository.stage(uris.distinct())
            _shareResults.send(ShareResult(stagedIds = result.staged.map { it.id }, failures = result.failures))
        }
    }

    fun onOpeningPlayed() {
        viewModelScope.launch { settingsRepository.setOpeningPlayedVersion(BuildConfig.VERSION_CODE) }
    }

    fun onAuthenticationStarted() = appLockManager.onAuthenticationStarted()

    fun onAuthenticationFinished(success: Boolean) = appLockManager.onAuthenticationFinished(success)

    /** The phone has no screen lock any more: the user chose to go on, which turns the app lock off. */
    fun onContinueWithoutLock() {
        viewModelScope.launch { securitySettings.setLockEnabled(false) }
    }

    /** A reminder notification (or its "Mark as renewed" action) was tapped. */
    fun onNotificationOpened(target: NotificationTarget) {
        // Actions don't auto-cancel their notification; tapping either one means "seen".
        if (target is NotificationTarget.Document) notificationHelper.cancelReminder(target.documentId)
        _notificationTargets.trySend(target)
    }
}
