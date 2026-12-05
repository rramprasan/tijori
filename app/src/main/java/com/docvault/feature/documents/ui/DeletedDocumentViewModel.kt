package com.docvault.feature.documents.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.docvault.feature.documents.domain.DocumentRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * App-level "Undo" for a deleted document (section 8). Lives with the activity (the NavHost
 * creates it), so the snackbar can outlive the closed detail screen.
 */
@HiltViewModel
class DeletedDocumentViewModel @Inject constructor(
    private val documentRepository: DocumentRepository,
) : ViewModel() {

    private val _undoFailed = Channel<Unit>(Channel.CONFLATED)

    /** Emits when Undo couldn't bring the document back. */
    val undoFailed: Flow<Unit> = _undoFailed.receiveAsFlow()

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
