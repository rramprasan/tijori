package com.docvault.feature.documents.ui.detail

import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.docvault.feature.documents.domain.Attachment
import com.docvault.feature.documents.domain.DeleteResult
import com.docvault.feature.documents.domain.DocumentDetails
import com.docvault.feature.documents.domain.DocumentRepository
import com.docvault.feature.reminders.domain.Reminder
import com.docvault.feature.reminders.domain.ReminderPreferencesRepository
import com.docvault.feature.reminders.domain.ReminderRepeat
import com.docvault.feature.reminders.domain.ReminderRepository
import com.docvault.feature.reminders.domain.ReminderType
import com.docvault.navigation.DocumentDetailRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

sealed interface DocumentDetailUiState {
    data object Loading : DocumentDetailUiState

    /** The document does not exist (deleted elsewhere, or a stale link). */
    data object NotFound : DocumentDetailUiState

    data class Content(val details: DocumentDetails) : DocumentDetailUiState
}

sealed interface DocumentDetailEvent {
    /** Deleted; the screen closes and the app offers Undo (section 8). */
    data class Deleted(val result: DeleteResult) : DocumentDetailEvent
    data class ReminderDeleted(val reminder: Reminder) : DocumentDetailEvent
}

@HiltViewModel
class DocumentDetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val documentRepository: DocumentRepository,
    private val reminderRepository: ReminderRepository,
    private val reminderPreferences: ReminderPreferencesRepository,
) : ViewModel() {

    val documentId: Long = savedStateHandle.toRoute<DocumentDetailRoute>().documentId

    @Volatile
    private var deleting = false
    private var lastContent: DocumentDetailUiState.Content? = null

    val uiState: StateFlow<DocumentDetailUiState> = documentRepository.observeDetails(documentId)
        .map { details ->
            when {
                details != null -> DocumentDetailUiState.Content(details).also { lastContent = it }
                // Just deleted here: keep showing it while the screen closes (no "not found" flash).
                deleting -> lastContent ?: DocumentDetailUiState.NotFound
                else -> DocumentDetailUiState.NotFound
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DocumentDetailUiState.Loading)

    /** Null while loading; see [ReminderPreferencesRepository.notificationPermissionAsked]. */
    val notificationPermissionAsked: StateFlow<Boolean?> = reminderPreferences.notificationPermissionAsked
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _events = Channel<DocumentDetailEvent>(Channel.BUFFERED)
    val events: Flow<DocumentDetailEvent> = _events.receiveAsFlow()


    fun toggleFavorite() {
        val content = uiState.value as? DocumentDetailUiState.Content ?: return
        viewModelScope.launch {
            documentRepository.setFavorite(documentId, !content.details.document.isFavorite)
        }
    }

    fun delete() {
        if (deleting) return
        deleting = true
        viewModelScope.launch {
            val result = documentRepository.deleteWithUndo(documentId)
            if (result != null) _events.send(DocumentDetailEvent.Deleted(result))
        }
    }

    /** A URI to hand to another app (a temporary decrypted copy), or null if the file can't be read. */
    suspend fun shareableUri(attachment: Attachment): Uri? =
        try {
            documentRepository.shareableUri(attachment)
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            null
        }

    /**
     * Adds a custom reminder ([existing] == null) or edits one. Moving it to another date makes it
     * fire again; changing only the message or repeat keeps whether it already fired.
     */
    fun saveCustomReminder(existing: Reminder?, date: LocalDate, message: String, repeat: ReminderRepeat) {
        val base = existing ?: Reminder(documentId = documentId, type = ReminderType.CUSTOM, triggerDate = date)
        val reminder = base.copy(
            triggerDate = date,
            message = message,
            repeat = repeat,
            lastFiredAt = if (existing != null && existing.triggerDate == date) existing.lastFiredAt else null,
        )
        viewModelScope.launch { reminderRepository.save(reminder) }
    }

    fun setReminderEnabled(reminder: Reminder, enabled: Boolean) {
        viewModelScope.launch { reminderRepository.setEnabled(reminder.id, enabled) }
    }

    fun deleteReminder(reminder: Reminder) {
        viewModelScope.launch {
            reminderRepository.delete(reminder)
            _events.send(DocumentDetailEvent.ReminderDeleted(reminder))
        }
    }

    fun undoDeleteReminder(reminder: Reminder) {
        viewModelScope.launch { reminderRepository.restore(reminder) }
    }

    fun onNotificationPermissionAsked() {
        viewModelScope.launch { reminderPreferences.setNotificationPermissionAsked() }
    }
}
