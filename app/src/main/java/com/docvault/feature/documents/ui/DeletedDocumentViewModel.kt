package com.docvault.feature.documents.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.docvault.feature.documents.domain.DeleteResult
import com.docvault.feature.documents.domain.DocumentRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * App-level delete and "Undo" for a document (section 8). Lives with the activity (the NavHost
 * creates it), so the delete and the snackbar outlive the closed detail screen.
 */
@HiltViewModel
class DeletedDocumentViewModel @Inject constructor(
    private val documentRepository: DocumentRepository,
) : ViewModel() {

    private val _undoFailed = Channel<Unit>(Channel.CONFLATED)
    private val _deleted = Channel<DeleteResult>(Channel.BUFFERED)

    /** A document was deleted ([delete]); the app offers Undo when [DeleteResult.undoable]. */
    val deleted: Flow<DeleteResult> = _deleted.receiveAsFlow()

    /** Emits when Undo couldn't bring the document back. */
    val undoFailed: Flow<Unit> = _undoFailed.receiveAsFlow()

    /**
     * Deletes the document (files set aside for Undo) [afterMillis] from now: its page closes
     * first, so the list underneath shows the card collapsing (section 11, D5). Runs in this
     * activity-wide scope, so rotating meanwhile doesn't cancel it.
     */
    fun delete(documentId: Long, afterMillis: Long) {
        viewModelScope.launch {
            delay(afterMillis)
            documentRepository.deleteWithUndo(documentId)?.let { _deleted.send(it) }
        }
    }

    fun undo(documentId: Long) {
        viewModelScope.launch {
            if (!documentRepository.undoDelete(documentId)) _undoFailed.send(Unit)
        }
    }

    /** The Undo snackbar is gone: delete the set-aside files for good. */
    fun finish(documentId: Long) {
        viewModelScope.launch { documentRepository.finishDelete(documentId) }
    }
}
