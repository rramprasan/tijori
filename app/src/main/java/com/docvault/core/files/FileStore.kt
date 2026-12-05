package com.docvault.core.files

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import com.docvault.core.security.DecryptedFileDescriptors
import com.docvault.core.security.VaultCipher
import com.docvault.feature.documents.domain.Attachment
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.time.Instant
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Owns the vault: `filesDir/vault/<documentId>/<uuid>.<ext>` (D3). Files are copied in, never
 * referenced by external URI. Returned [Attachment]s are not saved yet (id = 0): the repository
 * inserts the row.
 *
 * Since section 6 every vault file is encrypted ([VaultCipher], D37) and only ever read through
 * this class: [openInputStream] (images, thumbnails), [openPdf] (viewer, via a decrypting proxy
 * descriptor) and [shareableUri] (a temporary plain copy for another app, D38). Files from before
 * encryption still read fine until [encryptLegacyFiles] has converted them.
 *
 * Section 7 (restore): files from a backup are encrypted into a staging folder
 * (`filesDir/restore/<uuid>/`, same file system as the vault) and moved into place with a rename
 * once their rows are written ([stageEncrypted], [moveIntoVault]).
 */
@Singleton
class FileStore @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val contentSource: ContentSource,
    private val pdfTools: PdfTools,
    private val thumbnails: ThumbnailGenerator,
    private val cipher: VaultCipher,
    private val descriptors: DecryptedFileDescriptors,
) {
    private val vaultDir: File get() = File(context.filesDir, VAULT_DIR)
    private val shareDir: File get() = File(context.cacheDir, SHARE_DIR)
    private val restoreDir: File get() = File(context.filesDir, RESTORE_DIR)
    private val trashDir: File get() = File(context.filesDir, TRASH_DIR)

    /** Documents in `trash/` that can still be undone in this process ([emptyAllTrash] keeps them). */
    private val undoableTrash: MutableSet<Long> = java.util.concurrent.ConcurrentHashMap.newKeySet()

    /**
     * Copies [uri] (picker / share) into the vault folder of [documentId], encrypting on the way.
     * @throws FileImportException if the file is unsupported, too large or unreadable.
     */
    suspend fun importFromUri(documentId: Long, uri: Uri): Attachment = withContext(Dispatchers.IO) {
        val info = contentSource.inspect(uri)
        val target = newVaultFile(documentId, MimeTypes.extensionFor(info.mimeType, info.displayName))
        val size = writeEncrypted(target, info.displayName) { out -> contentSource.copy(uri, info.displayName, out) }
        newAttachment(documentId, target, info.displayName, info.mimeType, size)
    }

    /** Encrypts a staged [pending] file into the vault folder of [documentId] and deletes the staged copy. */
    suspend fun importPending(documentId: Long, pending: PendingFile): Attachment = withContext(Dispatchers.IO) {
        val target = newVaultFile(documentId, MimeTypes.extensionFor(pending.mimeType, pending.displayName))
        val size = writeEncrypted(target, pending.displayName) { out ->
            pending.file.inputStream().use { it.copyTo(out, BUFFER_SIZE) }
        }
        pending.file.delete()
        newAttachment(documentId, target, pending.displayName, pending.mimeType, size)
    }

    /**
     * Combines staged [images] into one PDF named [displayName] in the vault folder of
     * [documentId]. The staged images are left in place (the caller discards them).
     */
    suspend fun importImagesAsPdf(
        documentId: Long,
        images: List<PendingFile>,
        displayName: String,
    ): Attachment = withContext(Dispatchers.IO) {
        require(images.all { it.isImage }) { "Only images can be combined into a PDF" }
        val target = newVaultFile(documentId, PDF_EXTENSION)
        val size = writeEncrypted(target, displayName) { out -> pdfTools.writeImagesAsPdf(images.map { it.file }, out) }
        newAttachment(documentId, target, displayName, MimeTypes.PDF, size)
    }

    /**
     * The stored (encrypted) file of [attachment]. Refuses paths that escape the vault (e.g. a
     * crafted `../` path from a restored backup). Its bytes are ciphertext: read through
     * [openInputStream] / [openPdf].
     */
    fun resolve(attachment: Attachment): File = resolveStoredPath(attachment.storedPath)

    /** True if the stored file of [attachment] exists. Blocking. */
    fun hasFile(attachment: Attachment): Boolean = try {
        resolve(attachment).isFile
    } catch (_: SecurityException) {
        false
    }

    /** The decrypted contents of [attachment]. Blocking: call on IO. */
    fun openInputStream(attachment: Attachment): InputStream = cipher.openInputStream(resolve(attachment))

    /** The PDF thumbnail of [attachment] (encrypted file; read with [ThumbnailGenerator.openThumbnail]). */
    suspend fun pdfThumbnail(attachment: Attachment): File =
        thumbnails.pdfThumbnail(ThumbnailGenerator.keyForStoredPath(attachment.storedPath)) {
            descriptors.open(resolve(attachment))
        }

    /**
     * A `content://` URI for sharing / "Open with". Decrypts a temporary copy into
     * `cacheDir/share/` (deleted about an hour later by [ShareCleanupWorker], D38). Callers must add
     * `FLAG_GRANT_READ_URI_PERMISSION`; the receiving app sees the original file name.
     */
    suspend fun shareableUri(attachment: Attachment): Uri = withContext(Dispatchers.IO) {
        shareDir.mkdirs()
        val extension = MimeTypes.extensionFor(attachment.mimeType, attachment.displayName)
        val target = File(shareDir, "${UUID.randomUUID()}.$extension")
        val part = File(shareDir, target.name + PART_SUFFIX)
        try {
            openInputStream(attachment).use { input ->
                part.outputStream().use { out -> input.copyTo(out, BUFFER_SIZE) }
            }
            if (!part.renameTo(target)) throw IOException("Could not prepare ${attachment.displayName}")
        } finally {
            part.delete()
        }
        ShareCleanupWorker.schedule(context)
        FileProvider.getUriForFile(context, authority(context), target)
            .buildUpon()
            .appendQueryParameter(VaultFileProvider.PARAM_DISPLAY_NAME, attachment.displayName)
            .build()
    }

    /** Opens a stored PDF for page-by-page viewing (decrypted on the fly, nothing written). */
    suspend fun openPdf(attachment: Attachment): PdfPageRenderer = withContext(Dispatchers.IO) {
        PdfPageRenderer.open(pdfTools, descriptors.open(resolve(attachment)))
    }

    /** Deletes the stored file of [attachment] and its cached thumbnail. */
    suspend fun delete(attachment: Attachment) = withContext(Dispatchers.IO) {
        runCatching { resolve(attachment).delete() }
        thumbnails.deleteWithPrefix(ThumbnailGenerator.keyForStoredPath(attachment.storedPath))
        File(vaultDir, attachment.documentId.toString()).deleteIfEmptyDir()
    }

    /** Deletes `vault/<documentId>/` with everything in it, plus the document's thumbnails. */
    suspend fun deleteAllFor(documentId: Long) = withContext(Dispatchers.IO) {
        File(vaultDir, documentId.toString()).deleteRecursively()
        thumbnails.deleteWithPrefix(ThumbnailGenerator.prefixForDocument(documentId))
    }

    /**
     * Moves `vault/<documentId>/` to `trash/<documentId>/` (section 8 "Undo" for delete).
     * Files stay encrypted; nothing happens when the document has no files.
     */
    suspend fun moveToTrash(documentId: Long) = withContext(Dispatchers.IO) {
        undoableTrash += documentId
        val source = File(vaultDir, documentId.toString())
        if (!source.exists()) return@withContext
        val target = File(trashDir, documentId.toString())
        target.deleteRecursively()
        trashDir.mkdirs()
        if (!source.renameTo(target)) throw IOException("Could not move files of document $documentId to the trash")
    }

    /** Moves `trash/<documentId>/` back into the vault (undo). False if it isn't there or can't move. */
    suspend fun restoreFromTrash(documentId: Long): Boolean = withContext(Dispatchers.IO) {
        undoableTrash -= documentId
        val source = File(trashDir, documentId.toString())
        if (!source.exists()) return@withContext true
        val target = File(vaultDir, documentId.toString())
        if (target.exists()) return@withContext false
        vaultDir.mkdirs()
        source.renameTo(target)
    }

    /** Makes a delete final: removes `trash/<documentId>/` and the document's thumbnails. */
    suspend fun emptyTrash(documentId: Long) = withContext(Dispatchers.IO) {
        undoableTrash -= documentId
        File(trashDir, documentId.toString()).deleteRecursively()
        thumbnails.deleteWithPrefix(ThumbnailGenerator.prefixForDocument(documentId))
    }

    /** Deletes what is left in `trash/` by deletes whose Undo window ended with an earlier process. */
    suspend fun emptyAllTrash() = withContext(Dispatchers.IO) {
        trashDir.listFiles()?.forEach { dir ->
            val documentId = dir.name.toLongOrNull()
            if (documentId != null && documentId in undoableTrash) return@forEach
            documentId?.let { thumbnails.deleteWithPrefix(ThumbnailGenerator.prefixForDocument(it)) }
            dir.deleteRecursively()
        }
        Unit
    }

    /** Bytes used by the encrypted vault files (documents' attachments). */
    suspend fun vaultSizeBytes(): Long = withContext(Dispatchers.IO) { vaultDir.sizeBytes() }

    /** Bytes used by cached PDF thumbnails (rebuilt on demand). */
    suspend fun thumbnailCacheSizeBytes(): Long = thumbnails.cacheSizeBytes()

    /** Deletes every cached thumbnail; they are rendered again when next shown. */
    suspend fun clearThumbnailCache() = thumbnails.deleteAll()

    /** Deletes temporary share copies older than [maxAgeMillis]. */
    suspend fun deleteSharedCopies(maxAgeMillis: Long) = withContext(Dispatchers.IO) {
        val cutoff = System.currentTimeMillis() - maxAgeMillis
        shareDir.listFiles()?.filter { it.lastModified() <= cutoff }?.forEach { it.delete() }
        Unit
    }

    /**
     * One-time migration (section 6): encrypts every vault file written before encryption and
     * drops the plain thumbnail cache. Safe to re-run and to run while the app is in use: each
     * file is encrypted into a `.part` file and renamed over the original in one step, and reads
     * accept both formats. Returns the number of files encrypted; failures are skipped and
     * retried next time (the return value is then null).
     */
    suspend fun encryptLegacyFiles(): Int? = withContext(Dispatchers.IO) {
        var encrypted = 0
        var failed = false
        vaultDir.walkTopDown()
            .filter { it.isFile && !it.name.endsWith(PART_SUFFIX) }
            .forEach { file ->
                try {
                    if (!cipher.isEncrypted(file)) {
                        writeEncrypted(file, file.name) { out -> file.inputStream().use { it.copyTo(out, BUFFER_SIZE) } }
                        encrypted++
                    }
                } catch (_: Exception) {
                    // Deleted meanwhile, or unreadable: try again on the next start.
                    failed = true
                }
            }
        thumbnails.deleteAll()
        if (failed) null else encrypted
    }

    /** A new, empty staging folder for one restore: `filesDir/restore/<uuid>/`. */
    fun newRestoreStagingDir(): File {
        val dir = File(restoreDir, UUID.randomUUID().toString())
        if (!dir.mkdirs()) throw IOException("Could not create a restore folder")
        return dir
    }

    /**
     * Encrypts [input] into a new file in [dir] (a restore staging folder). Reads at most
     * [maxBytes] plaintext bytes; [onBytes] is told about every chunk copied. Returns the file and
     * its plaintext size. Blocking: call on IO.
     * @throws IOException if reading or writing fails, or [input] is longer than [maxBytes].
     */
    fun stageEncrypted(dir: File, input: InputStream, maxBytes: Long, onBytes: (Int) -> Unit): StagedVaultFile {
        val target = File(dir, UUID.randomUUID().toString())
        try {
            val size = target.outputStream().use { file ->
                val out = cipher.encryptingStream(file)
                val buffer = ByteArray(BUFFER_SIZE)
                var total = 0L
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    total += read
                    if (total > maxBytes) throw IOException("File is larger than declared")
                    out.write(buffer, 0, read)
                    onBytes(read)
                }
                out.finish()
                file.fd.sync()
                out.plaintextBytes
            }
            return StagedVaultFile(target, size)
        } catch (e: Exception) {
            target.delete()
            throw e
        }
    }

    /** A new stored path (relative to the vault) for a restored file of [documentId]. */
    fun newStoredPath(documentId: Long, mimeType: String, displayName: String): String {
        require(documentId > 0) { "Save the document before adding files" }
        return "$documentId/${UUID.randomUUID()}.${MimeTypes.extensionFor(mimeType, displayName)}"
    }

    /** Moves a staged encrypted file to [storedPath] in the vault (a rename; same file system). Blocking. */
    fun moveIntoVault(staged: File, storedPath: String) {
        val target = resolveStoredPath(storedPath)
        val dir = target.parentFile ?: throw IOException("No folder for $storedPath")
        if (!dir.isDirectory && !dir.mkdirs()) throw IOException("Could not create ${dir.name}")
        if (!staged.renameTo(target)) throw IOException("Could not move a restored file into place")
    }

    /** Undoes [moveIntoVault] (the restore's database write failed). Blocking. */
    fun deleteStoredPath(storedPath: String) {
        runCatching {
            val file = resolveStoredPath(storedPath)
            file.delete()
            file.parentFile?.deleteIfEmptyDir()
        }
    }

    /** Deletes a restore staging folder and whatever is left in it. */
    suspend fun deleteRestoreStaging(dir: File) = withContext(Dispatchers.IO) {
        dir.deleteRecursively()
        Unit
    }

    /** Deletes restore staging folders older than [maxAgeMillis] (left by a restore that was killed). */
    suspend fun deleteStaleRestoreStaging(maxAgeMillis: Long) = withContext(Dispatchers.IO) {
        val cutoff = System.currentTimeMillis() - maxAgeMillis
        restoreDir.listFiles()?.filter { it.lastModified() <= cutoff }?.forEach { it.deleteRecursively() }
        Unit
    }

    /** The vault file for [storedPath]; refuses paths that escape the vault (e.g. `../`). */
    private fun resolveStoredPath(storedPath: String): File {
        val root = vaultDir.canonicalFile
        val file = File(root, storedPath).canonicalFile
        if (!file.path.startsWith(root.path + File.separator)) {
            throw SecurityException("Attachment path is outside the vault")
        }
        return file
    }

    /**
     * Writes [target] encrypted: [write] streams plaintext into the given stream. Goes through a
     * `.part` file, so a failure never leaves a half-written file. Returns the plaintext size.
     */
    private fun writeEncrypted(target: File, displayName: String, write: (OutputStream) -> Unit): Long {
        target.parentFile?.mkdirs()
        val part = File(target.parentFile, target.name + PART_SUFFIX)
        try {
            val size = part.outputStream().use { file ->
                val out = cipher.encryptingStream(file)
                write(out)
                out.finish()
                file.fd.sync()
                out.plaintextBytes
            }
            if (!part.renameTo(target)) throw IOException("Could not move ${part.name} into place")
            return size
        } catch (e: FileImportException) {
            throw e
        } catch (e: Exception) {
            throw FileImportException.Unreadable(displayName, e)
        } finally {
            part.delete()
        }
    }

    private fun newVaultFile(documentId: Long, extension: String): File {
        require(documentId > 0) { "Save the document before adding files" }
        val dir = File(vaultDir, documentId.toString())
        if (!dir.isDirectory && !dir.mkdirs()) throw FileImportException.Unreadable(dir.name)
        return File(dir, "${UUID.randomUUID()}.$extension")
    }

    private fun newAttachment(documentId: Long, file: File, displayName: String, mimeType: String, size: Long) =
        Attachment(
            documentId = documentId,
            displayName = displayName,
            mimeType = mimeType,
            storedPath = "$documentId/${file.name}",
            sizeBytes = size,
            pageCount = if (MimeTypes.isPdf(mimeType)) pageCount(file) else null,
            createdAt = Instant.now(),
        )

    private fun pageCount(file: File): Int? = try {
        pdfTools.pageCount(descriptors.open(file))
    } catch (_: Exception) {
        null
    }

    private fun File.sizeBytes(): Long = walkTopDown().filter { it.isFile }.sumOf { it.length() }

    private fun File.deleteIfEmptyDir() {
        if (isDirectory && list().isNullOrEmpty()) delete()
    }

    /** A file encrypted into a restore staging folder; [size] is its plaintext size. */
    class StagedVaultFile(val file: File, val size: Long)

    companion object {
        private const val VAULT_DIR = "vault"
        private const val SHARE_DIR = "share"
        private const val RESTORE_DIR = "restore"
        private const val TRASH_DIR = "trash"
        private const val PDF_EXTENSION = "pdf"
        private const val PART_SUFFIX = ".part"
        private const val BUFFER_SIZE = 64 * 1024

        fun authority(context: Context): String = "${context.packageName}.fileprovider"
    }
}
