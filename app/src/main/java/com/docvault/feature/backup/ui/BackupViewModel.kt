package com.docvault.feature.backup.ui

import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.docvault.feature.backup.domain.BackupError
import com.docvault.feature.backup.domain.BackupException
import com.docvault.feature.backup.domain.BackupJob
import com.docvault.feature.backup.domain.BackupRepository
import com.docvault.feature.backup.domain.BackupSummary
import com.docvault.feature.backup.domain.RestoreMode
import com.docvault.feature.cards.domain.CardRepository
import com.docvault.feature.documents.domain.DocumentRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.util.UUID
import javax.inject.Inject

/** A dialog step of the backup / restore flow. */
sealed interface BackupDialog {
    /**
     * The file was created by the picker; ask for an optional password. [unlockingCards]: waiting
     * for the fingerprint / PIN that lets full card numbers into a password backup (section 13).
     */
    data class ExportOptions(
        val target: Uri,
        val unlockingCards: Boolean = false,
        val cardsUnlockFailed: Boolean = false,
    ) : BackupDialog

    data class RestorePassword(val source: Uri, val wrongPassword: Boolean) : BackupDialog

    /** Checked and ready: Replace or Merge? */
    data class RestoreConfirm(val source: Uri, val summary: BackupSummary, val defaultMode: RestoreMode) : BackupDialog

    /** The picked file can't be restored. */
    data class Error(val error: BackupError) : BackupDialog
}

/** One-off requests to the screen. */
sealed interface BackupEvent {
    /** Show the fingerprint / PIN prompt, then call [BackupViewModel.onCardsUnlocked]. */
    data object UnlockCards : BackupEvent

    /** The prompt succeeded but the card key is still locked: ask for the PIN screen. */
    data object ConfirmCredential : BackupEvent
}

data class BackupUiState(
    val lastBackupAt: Instant? = null,
    /** A backup or restore in progress (started here or earlier). */
    val running: BackupJob.Running? = null,
    /** The outcome of the job started on this screen, until dismissed. */
    val finished: BackupJob? = null,
    /** Reading the picked backup (password check can take a second). */
    val checking: Boolean = false,
    val dialog: BackupDialog? = null,
) {
    val canStart: Boolean get() = running == null && !checking
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class BackupViewModel @Inject constructor(
    private val repository: BackupRepository,
    documentRepository: DocumentRepository,
    private val cardRepository: CardRepository,
    private val savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val dialog = MutableStateFlow<BackupDialog?>(null)
    private val checking = MutableStateFlow(false)

    /** Kept in memory only, between the password check and the start of the restore. */
    private var restorePassword: CharArray? = null

    /** Kept in memory only, while the card numbers are being unlocked for a password backup. */
    private var exportPassword: CharArray? = null

    private val _events = Channel<BackupEvent>(Channel.BUFFERED)
    val events: Flow<BackupEvent> = _events.receiveAsFlow()

    private val documentCount: StateFlow<Int> = documentRepository.observeCount()
        .stateIn(viewModelScope, SharingStarted.Eagerly, 0)

    /** The job started from this screen; survives rotation and process death. */
    private val ownJobId = savedStateHandle.getStateFlow<String?>(KEY_JOB_ID, null)
    private val acknowledgedJobId = savedStateHandle.getStateFlow<String?>(KEY_ACKNOWLEDGED_ID, null)

    private val ownJob = ownJobId.flatMapLatest { id ->
        if (id == null) flowOf(null) else repository.observeJob(UUID.fromString(id))
    }

    private val dialogState = combine(dialog, checking) { dialog, checking -> dialog to checking }

    val uiState: StateFlow<BackupUiState> = combine(
        repository.lastBackupAt,
        repository.observeActiveJob(),
        ownJob,
        acknowledgedJobId,
        dialogState,
    ) { lastBackupAt, active, own, acknowledged, (dialog, checking) ->
        BackupUiState(
            lastBackupAt = lastBackupAt,
            running = (own as? BackupJob.Running) ?: (active as? BackupJob.Running),
            finished = own?.takeIf { it !is BackupJob.Running && it.id.toString() != acknowledged },
            checking = checking,
            dialog = dialog,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), BackupUiState())

    /** e.g. `Tijori-backup-2026-12-04.dvbak` (D45). */
    fun suggestedFileName(today: LocalDate = LocalDate.now()): String = "Tijori-backup-$today.dvbak"

    // --- Backup ---

    fun onBackupTargetPicked(target: Uri?) {
        if (target != null) dialog.value = BackupDialog.ExportOptions(target)
    }

    /**
     * [password] null = no password: card numbers are left out (only their last 4 digits).
     * With a password and saved full card numbers, the screen first asks for a fingerprint or PIN.
     */
    fun onExportConfirmed(password: String?) {
        val options = dialog.value as? BackupDialog.ExportOptions ?: return
        if (options.unlockingCards) return
        if (password == null) {
            startBackup(options.target, password = null, cardNumbers = null)
            return
        }
        val chars = password.toCharArray()
        dialog.value = options.copy(unlockingCards = true, cardsUnlockFailed = false)
        viewModelScope.launch {
            // Notices a removed screen lock first, so lost numbers don't ask for a prompt.
            cardRepository.checkKey()
            val hasNumbers = cardRepository.hasFullNumbers()
            if (dialog.value !is BackupDialog.ExportOptions) {
                chars.fill('\u0000') // Cancelled meanwhile.
                return@launch
            }
            if (hasNumbers) {
                clearExportPassword()
                exportPassword = chars
                _events.send(BackupEvent.UnlockCards)
            } else {
                startBackup(options.target, chars, cardNumbers = null)
            }
        }
    }

    /** The fingerprint / PIN prompt succeeded: read every card number within the key's 30 s. */
    fun onCardsUnlocked(afterCredential: Boolean = false) {
        val options = dialog.value as? BackupDialog.ExportOptions ?: return
        val password = exportPassword ?: return
        viewModelScope.launch {
            val numbers = cardRepository.revealAll()
            if (exportPassword !== password) {
                numbers?.values?.forEach { it.fill('\u0000') } // Cancelled meanwhile.
                return@launch
            }
            when {
                numbers != null -> {
                    exportPassword = null
                    startBackup(options.target, password, numbers)
                }
                afterCredential -> onCardsUnlockFailed()
                else -> _events.send(BackupEvent.ConfirmCredential)
            }
        }
    }

    fun onCardsUnlockFailed() {
        clearExportPassword()
        val options = dialog.value as? BackupDialog.ExportOptions ?: return
        dialog.value = options.copy(unlockingCards = false, cardsUnlockFailed = true)
    }

    /** The prompt was closed: back to the password dialog, which still has what was typed. */
    fun onCardsUnlockCancelled() {
        clearExportPassword()
        val options = dialog.value as? BackupDialog.ExportOptions ?: return
        dialog.value = options.copy(unlockingCards = false)
    }

    /** Takes over [password] and [cardNumbers] (the scheduler keeps its own password copy). */
    private fun startBackup(target: Uri, password: CharArray?, cardNumbers: Map<Long, CharArray>?) {
        savedStateHandle[KEY_JOB_ID] = repository.startBackup(target, password, cardNumbers).toString()
        password?.fill('\u0000')
        dialog.value = null
    }

    /** The picker already created an empty file: remove it again. */
    fun onExportCancelled() {
        val options = dialog.value as? BackupDialog.ExportOptions ?: return
        clearExportPassword()
        dialog.value = null
        viewModelScope.launch { repository.discardBackupFile(options.target) }
    }

    // --- Restore ---

    fun onRestoreSourcePicked(source: Uri?) {
        if (source != null) inspect(source, password = null)
    }

    fun onRestorePasswordEntered(password: String) {
        val step = dialog.value as? BackupDialog.RestorePassword ?: return
        inspect(step.source, password.toCharArray())
    }

    fun onRestoreConfirmed(mode: RestoreMode) {
        val step = dialog.value as? BackupDialog.RestoreConfirm ?: return
        savedStateHandle[KEY_JOB_ID] = repository.startRestore(step.source, restorePassword, mode).toString()
        clearPassword()
        dialog.value = null
    }

    fun onDialogDismissed() {
        clearPassword()
        dialog.value = null
    }

    // --- Result ---

    /** The result is on screen: its notification is no longer needed. */
    fun onResultShown() = repository.dismissResultNotification()

    fun onResultDismissed() {
        savedStateHandle[KEY_ACKNOWLEDGED_ID] = uiState.value.finished?.id?.toString()
    }

    private fun inspect(source: Uri, password: CharArray?) {
        if (checking.value) return
        checking.value = true
        dialog.value = null
        viewModelScope.launch {
            try {
                val summary = repository.inspect(source, password)
                clearPassword()
                restorePassword = password
                // An empty app (e.g. a new phone) takes everything as it was, categories included.
                val defaultMode = if (documentCount.value == 0) RestoreMode.REPLACE else RestoreMode.MERGE
                dialog.value = BackupDialog.RestoreConfirm(source, summary, defaultMode)
            } catch (e: BackupException) {
                password?.fill('\u0000')
                dialog.value = when (e.error) {
                    BackupError.PASSWORD_REQUIRED -> BackupDialog.RestorePassword(source, wrongPassword = false)
                    BackupError.WRONG_PASSWORD -> BackupDialog.RestorePassword(source, wrongPassword = true)
                    else -> BackupDialog.Error(e.error)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                password?.fill('\u0000')
                dialog.value = BackupDialog.Error(BackupError.UNKNOWN)
            } finally {
                checking.value = false
            }
        }
    }

    private fun clearPassword() {
        restorePassword?.fill('\u0000')
        restorePassword = null
    }

    private fun clearExportPassword() {
        exportPassword?.fill('\u0000')
        exportPassword = null
    }

    override fun onCleared() {
        clearPassword()
        clearExportPassword()
    }

    private companion object {
        const val KEY_JOB_ID = "backup_job_id"
        const val KEY_ACKNOWLEDGED_ID = "backup_acknowledged_id"
    }
}
