package com.docvault.feature.documents.domain

import android.net.Uri
import com.docvault.core.files.CameraTarget
import com.docvault.core.files.FileImportException
import com.docvault.core.files.PendingFile
import com.docvault.core.scanner.ScanResult
import kotlinx.coroutines.flow.StateFlow

/**
 * Files waiting to be attached to a document: picked files, camera photos and files shared
 * into the app. They are already copied into app-private staging. The list lives in memory;
 * staged files left over from a killed process are removed by [cleanUpStale].
 */
interface PendingFilesRepository {

    /** Pending files in the order they arrived. */
    val pending: StateFlow<List<PendingFile>>

    /** Copies each URI into staging and adds it to [pending]. Returns what was staged and what failed. */
    suspend fun stage(uris: List<Uri>): StageResult

    /**
     * Stages a document scan (section 9): every page as a JPEG and, for scans with two or more
     * pages, the scanner's PDF as well. All of them are added to [pending]; the caller decides
     * on save whether the pages or the PDF are attached (D55). The scanner's own files are
     * moved out of its output folder, so its URIs are never kept.
     */
    suspend fun stageScan(scan: ScanResult): StagedScan

    /** Where the camera should write the next photo. Pass its URI to `TakePicture`. */
    fun newCameraTarget(): CameraTarget

    /**
     * Call when `TakePicture` returns. On success the photo is added to [pending] and returned;
     * on cancel (or an empty file) the target is deleted and null is returned.
     * @throws FileImportException if the photo is too large.
     */
    suspend fun completeCameraCapture(path: String, success: Boolean): PendingFile?

    /** Removes [files] from [pending] and deletes whatever is left of them in staging. */
    suspend fun remove(files: List<PendingFile>)

    /** Deletes staged files older than a day (leftovers from a killed process). */
    suspend fun cleanUpStale()

    /**
     * Reads the text in a staged [file] on the device (section 12): a photo, or the first pages
     * of a PDF. Returns "" when there is none or the file can't be read.
     */
    suspend fun readText(file: PendingFile): String
}

/** Outcome of [PendingFilesRepository.stage]. */
data class StageResult(
    val staged: List<PendingFile>,
    val failures: List<FileImportException>,
)

/** Outcome of [PendingFilesRepository.stageScan]. [pdf] is null for one-page scans or if it failed. */
data class StagedScan(
    val pages: List<PendingFile>,
    val pdf: PendingFile?,
    val failures: List<FileImportException>,
)

/** Outcome of adding several files to a document: what was saved and what failed. */
data class AttachmentImportResult(
    val attachments: List<Attachment>,
    val failures: List<FileImportException>,
)
