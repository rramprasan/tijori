package com.docvault.core.files

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Temporary, app-private holding area for files that are not attached to a document yet:
 * - `cacheDir/camera/`   photos written by the camera app (exposed via FileProvider, write grant)
 * - `cacheDir/incoming/` copies of picked or shared files and document scans (never exposed)
 *
 * The ML Kit document scanner (section 9) writes its pages and PDF into
 * `cacheDir/mlkit_docscan_ui_client/`; [stageScannerOutput] moves them into `incoming/`.
 *
 * Copying a shared file right away matters: the sender's read grant ends with our activity.
 */
@Singleton
class StagingArea @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val contentSource: ContentSource,
    private val thumbnails: ThumbnailGenerator,
) {
    private val cameraDir: File get() = File(context.cacheDir, CAMERA_DIR)
    private val incomingDir: File get() = File(context.cacheDir, INCOMING_DIR)
    private val scannerDir: File get() = File(context.cacheDir, SCANNER_DIR)

    /** Copies [uri] into staging. @throws FileImportException */
    suspend fun stageFromUri(uri: Uri): PendingFile = withContext(Dispatchers.IO) {
        val info = contentSource.inspect(uri)
        val id = UUID.randomUUID().toString()
        val target = File(incomingDir, "$id.${MimeTypes.extensionFor(info.mimeType, info.displayName)}")
        contentSource.copyTo(uri, target, info.displayName)
        PendingFile(id = id, displayName = info.displayName, mimeType = info.mimeType, sizeBytes = target.length(), file = target)
    }

    /**
     * Moves one file written by the document scanner into staging, under [displayName].
     * `file://` URIs are only accepted inside the scanner's own output folder, so a crafted
     * result can't point at the database or other private files; `content://` is copied.
     * @throws FileImportException
     */
    suspend fun stageScannerOutput(uri: Uri, displayName: String, mimeType: String): PendingFile =
        withContext(Dispatchers.IO) {
            val id = UUID.randomUUID().toString()
            val target = File(incomingDir, "$id.${MimeTypes.extensionFor(mimeType, displayName)}")
            when (uri.scheme) {
                ContentResolver.SCHEME_FILE -> {
                    val source = uri.path?.let(::File)?.takeIf { it.isFile && it.isWithin(scannerDir) }
                        ?: throw FileImportException.Unreadable(displayName)
                    if (source.length() > FileLimits.MAX_IMPORT_BYTES) {
                        source.delete()
                        throw FileImportException.TooLarge(displayName, FileLimits.MAX_IMPORT_BYTES)
                    }
                    incomingDir.mkdirs()
                    // Same filesystem (both in cacheDir), so this is a cheap move; copy if it isn't.
                    if (!source.renameTo(target)) {
                        try {
                            source.copyTo(target, overwrite = true)
                        } catch (e: Exception) {
                            target.delete()
                            throw FileImportException.Unreadable(displayName, e)
                        } finally {
                            source.delete()
                        }
                    }
                }
                ContentResolver.SCHEME_CONTENT -> contentSource.copyTo(uri, target, displayName)
                else -> throw FileImportException.Unreadable(displayName)
            }
            PendingFile(id = id, displayName = displayName, mimeType = mimeType, sizeBytes = target.length(), file = target)
        }

    /** Deletes what the scanner wrote that was not staged (e.g. the PDF of a one-page scan). */
    suspend fun discardScannerOutput(uri: Uri) = withContext(Dispatchers.IO) {
        if (uri.scheme == ContentResolver.SCHEME_FILE) {
            uri.path?.let(::File)?.takeIf { it.isFile && it.isWithin(scannerDir) }?.delete()
        }
        Unit
    }

    /** A new, empty camera output location. Cheap; safe to call on the main thread. */
    fun newCameraTarget(): CameraTarget {
        cameraDir.mkdirs()
        val file = File(cameraDir, "${UUID.randomUUID()}.jpg")
        val uri = FileProvider.getUriForFile(context, FileStore.authority(context), file)
        return CameraTarget(path = file.absolutePath, uri = uri)
    }

    /** Turns a finished camera capture into a pending file, or null if nothing was written. */
    suspend fun pendingFromCamera(path: String): PendingFile? = withContext(Dispatchers.IO) {
        val file = cameraFile(path) ?: return@withContext null
        if (!file.isFile || file.length() == 0L) {
            file.delete()
            return@withContext null
        }
        if (file.length() > FileLimits.MAX_IMPORT_BYTES) {
            file.delete()
            throw FileImportException.TooLarge(file.name, FileLimits.MAX_IMPORT_BYTES)
        }
        val name = "IMG_${LocalDateTime.now().format(PHOTO_NAME_FORMAT)}.jpg"
        PendingFile(
            id = file.nameWithoutExtension,
            displayName = name,
            mimeType = MimeTypes.JPEG,
            sizeBytes = file.length(),
            file = file,
        )
    }

    /** Deletes an unused camera output location (capture cancelled). */
    suspend fun discardCameraTarget(path: String) = withContext(Dispatchers.IO) {
        cameraFile(path)?.delete()
        Unit
    }

    /** Deletes a staged file and its thumbnail (no-op if it was already moved into the vault). */
    suspend fun discard(pending: PendingFile) = withContext(Dispatchers.IO) {
        if (pending.file.isInside(cameraDir) || pending.file.isInside(incomingDir)) pending.file.delete()
        thumbnails.deleteWithPrefix(ThumbnailGenerator.keyForPending(pending.id))
    }

    /** Removes staged files (and pending thumbnails) older than [maxAgeMillis]: leftovers from a killed process. */
    suspend fun deleteOlderThan(maxAgeMillis: Long) = withContext(Dispatchers.IO) {
        val cutoff = System.currentTimeMillis() - maxAgeMillis
        listOf(cameraDir, incomingDir).forEach { dir ->
            dir.listFiles()?.filter { it.lastModified() < cutoff }?.forEach { it.delete() }
        }
        // Scanner output that was never picked up (process killed while returning from a scan).
        scannerDir.walkBottomUp().filter { it != scannerDir && it.lastModified() < cutoff }.forEach { it.delete() }
        Unit
    }

    /** Only accept paths inside the camera folder (the path round-trips through saved state). */
    private fun cameraFile(path: String): File? = File(path).takeIf { it.isInside(cameraDir) }

    private fun File.isInside(dir: File): Boolean =
        canonicalFile.parentFile?.path == dir.canonicalFile.path

    /** Anywhere below [dir] (the scanner may use sub-folders). */
    private fun File.isWithin(dir: File): Boolean =
        canonicalFile.path.startsWith(dir.canonicalFile.path + File.separator)

    companion object {
        private const val CAMERA_DIR = "camera"
        private const val INCOMING_DIR = "incoming"

        /** Where the ML Kit document scanner writes its result inside our cacheDir. */
        private const val SCANNER_DIR = "mlkit_docscan_ui_client"
        private val PHOTO_NAME_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss", Locale.ROOT)
    }
}
