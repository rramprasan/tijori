package com.docvault.feature.documents.ui.viewer

import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.docvault.core.files.MimeTypes
import com.docvault.core.files.PdfPageRenderer
import com.docvault.feature.documents.domain.Attachment
import com.docvault.feature.documents.domain.DocumentRepository
import com.docvault.navigation.ViewerRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface ViewerUiState {
    data object Loading : ViewerUiState

    /** The attachment row no longer exists. */
    data object NotFound : ViewerUiState

    data class Image(val attachment: Attachment) : ViewerUiState

    /** [pageAspectRatios] = width / height per page, so pages keep their size before rendering. */
    data class Pdf(val attachment: Attachment, val pageAspectRatios: List<Float>) : ViewerUiState

    /** The file exists but can't be shown (damaged or password-protected PDF). It can still be shared. */
    data class Unreadable(val attachment: Attachment) : ViewerUiState
}

@HiltViewModel
class ViewerViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val documentRepository: DocumentRepository,
) : ViewModel() {

    private val attachmentId = savedStateHandle.toRoute<ViewerRoute>().attachmentId

    private val _uiState = MutableStateFlow<ViewerUiState>(ViewerUiState.Loading)
    val uiState: StateFlow<ViewerUiState> = _uiState.asStateFlow()

    private var pdf: PdfPageRenderer? = null

    init {
        viewModelScope.launch { load() }
    }

    private suspend fun load() {
        val attachment = documentRepository.getAttachment(attachmentId)
        _uiState.value = when {
            attachment == null -> ViewerUiState.NotFound
            MimeTypes.isPdf(attachment.mimeType) -> try {
                val renderer = documentRepository.openPdf(attachment)
                pdf = renderer
                ViewerUiState.Pdf(attachment, renderer.pageSizes.map { it.aspectRatio })
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                ViewerUiState.Unreadable(attachment)
            }
            else -> ViewerUiState.Image(attachment)
        }
    }

    /** Renders PDF page [index] [widthPx] wide (null if the PDF is closed or the page fails). */
    suspend fun renderPage(index: Int, widthPx: Int): Bitmap? =
        try {
            pdf?.render(index, widthPx)
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            null
        }

    /** A URI to hand to another app (a temporary decrypted copy), or null if the file can't be read. */
    suspend fun shareableUri(attachment: Attachment): Uri? =
        try {
            documentRepository.shareableUri(attachment)
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            null
        }

    override fun onCleared() {
        pdf?.close()
        pdf = null
    }
}
