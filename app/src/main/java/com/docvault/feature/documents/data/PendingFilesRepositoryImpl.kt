package com.docvault.feature.documents.data

import com.docvault.core.ocr.TextReader
import android.net.Uri
import com.docvault.core.files.CameraTarget
import com.docvault.core.files.FileImportException
import com.docvault.core.files.MimeTypes
import com.docvault.core.files.PendingFile
import com.docvault.core.files.StagingArea
import com.docvault.core.scanner.ScanResult
import com.docvault.feature.documents.domain.PendingFilesRepository
import com.docvault.feature.documents.domain.StageResult
import com.docvault.feature.documents.domain.StagedScan
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PendingFilesRepositoryImpl @Inject constructor(
    private val stagingArea: StagingArea,
    private val textReader: TextReader,
) : PendingFilesRepository {

    private val _pending = MutableStateFlow<List<PendingFile>>(emptyList())
    override val pending: StateFlow<List<PendingFile>> = _pending.asStateFlow()

    override suspend fun stage(uris: List<Uri>): StageResult {
        val staged = mutableListOf<PendingFile>()
        val failures = mutableListOf<FileImportException>()
        uris.distinct().forEach { uri ->
            try {
                val file = stagingArea.stageFromUri(uri)
                _pending.update { it + file }
                staged += file
            } catch (e: FileImportException) {
                failures += e
            }
        }
        return StageResult(staged, failures)
    }

    override suspend fun stageScan(scan: ScanResult): StagedScan {
        val baseName = "Scan_" + LocalDateTime.now().format(SCAN_NAME_FORMAT)
        val pages = mutableListOf<PendingFile>()
        val failures = mutableListOf<FileImportException>()
        val pageCount = scan.pageUris.size
        scan.pageUris.forEachIndexed { index, uri ->
            val name = if (pageCount == 1) "$baseName.jpg" else "${baseName}_${index + 1}.jpg"
            try {
                pages += stagingArea.stageScannerOutput(uri, name, MimeTypes.JPEG)
            } catch (e: FileImportException) {
                failures += e
            }
        }
        // A one-page scan is just an image; its PDF would only duplicate it (D55).
        var pdf: PendingFile? = null
        val pdfUri = scan.pdfUri
        if (pdfUri != null) {
            if (pageCount >= 2 && failures.isEmpty()) {
                try {
                    pdf = stagingArea.stageScannerOutput(pdfUri, "$baseName.pdf", MimeTypes.PDF)
                } catch (_: FileImportException) {
                    // Not fatal: the pages are staged, and "Save photos as one PDF" can still combine them.
                }
            } else {
                stagingArea.discardScannerOutput(pdfUri)
            }
        }
        _pending.update { it + pages + listOfNotNull(pdf) }
        return StagedScan(pages, pdf, failures)
    }

    override fun newCameraTarget(): CameraTarget = stagingArea.newCameraTarget()

    override suspend fun completeCameraCapture(path: String, success: Boolean): PendingFile? {
        if (!success) {
            stagingArea.discardCameraTarget(path)
            return null
        }
        val photo = stagingArea.pendingFromCamera(path) ?: return null
        _pending.update { list -> if (list.any { it.id == photo.id }) list else list + photo }
        return photo
    }

    override suspend fun remove(files: List<PendingFile>) {
        val ids = files.mapTo(HashSet()) { it.id }
        _pending.update { list -> list.filterNot { it.id in ids } }
        files.forEach { stagingArea.discard(it) }
    }

    override suspend fun cleanUpStale() {
        stagingArea.deleteOlderThan(TimeUnit.DAYS.toMillis(1))
    }

    override suspend fun readText(file: PendingFile): String =
        textReader.read(file.file, file.mimeType, TextReader.SUGGESTION_PDF_PAGES)

    private companion object {
        val SCAN_NAME_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss", Locale.ROOT)
    }
}
