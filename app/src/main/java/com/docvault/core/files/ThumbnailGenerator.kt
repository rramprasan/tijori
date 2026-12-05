package com.docvault.core.files

import android.content.Context
import android.graphics.Bitmap
import android.os.ParcelFileDescriptor
import com.docvault.core.security.VaultCipher
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * PDF thumbnails: page 1 rendered to PNG in `cacheDir/thumbs/` (safe to delete; rebuilt on
 * demand). Image thumbnails need no files: Coil decodes the stored image at the needed size.
 *
 * Thumbnails show document content, so they are encrypted like vault files (section 6); read
 * them with [openThumbnail].
 */
@Singleton
class ThumbnailGenerator @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val pdfTools: PdfTools,
    private val cipher: VaultCipher,
) {
    private val thumbsDir: File get() = File(context.cacheDir, THUMBS_DIR)

    /**
     * Returns the cached (encrypted) thumbnail under [key], rendering page 1 of the PDF that
     * [openPdf] opens first if needed.
     */
    suspend fun pdfThumbnail(key: String, openPdf: () -> ParcelFileDescriptor): File = withContext(Dispatchers.IO) {
        val target = File(thumbsDir, "$key.png")
        if (target.isFile && target.length() > 0) return@withContext target
        thumbsDir.mkdirs()
        val bitmap = pdfTools.renderFirstPage(openPdf(), THUMBNAIL_WIDTH_PX)
        // Unique temp name: two requests for the same thumbnail may race; the last rename wins.
        val part = File(thumbsDir, "$key.${UUID.randomUUID()}.part")
        try {
            part.outputStream().use { file ->
                val out = cipher.encryptingStream(file)
                if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) throw IOException("PNG encode failed")
                out.finish()
            }
            if (!part.renameTo(target)) throw IOException("Could not move thumbnail into place")
        } finally {
            bitmap.recycle()
            part.delete()
        }
        target
    }

    /** Decrypted contents of a thumbnail returned by [pdfThumbnail]. Blocking. */
    fun openThumbnail(file: File): InputStream = cipher.openInputStream(file)

    /** Deletes every cached thumbnail (e.g. plain ones written before encryption). */
    suspend fun deleteAll() = withContext(Dispatchers.IO) {
        thumbsDir.deleteRecursively()
        Unit
    }

    /** Bytes used by cached thumbnails. */
    suspend fun cacheSizeBytes(): Long = withContext(Dispatchers.IO) {
        thumbsDir.listFiles()?.sumOf { it.length() } ?: 0L
    }

    /** Deletes every cached thumbnail whose key starts with [keyPrefix]. */
    suspend fun deleteWithPrefix(keyPrefix: String) = withContext(Dispatchers.IO) {
        thumbsDir.listFiles { file -> file.name.startsWith(keyPrefix) }?.forEach { it.delete() }
        Unit
    }

    companion object {
        private const val THUMBS_DIR = "thumbs"
        private const val THUMBNAIL_WIDTH_PX = 480

        /** Thumbnail key for a stored attachment path such as `12/3f2a….pdf` → `12_3f2a…`. */
        fun keyForStoredPath(storedPath: String): String =
            storedPath.substringBeforeLast('.').replace('/', '_')

        /** Prefix shared by all thumbnails of one document. */
        fun prefixForDocument(documentId: Long): String = "${documentId}_"

        fun keyForPending(pendingId: String): String = "pending_$pendingId"
    }
}
