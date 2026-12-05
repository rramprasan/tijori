package com.docvault.core.files

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.OutputStream
import javax.inject.Inject
import javax.inject.Singleton

/** What we learned about an external file before copying it. */
data class SourceInfo(val displayName: String, val mimeType: String, val reportedSize: Long?)

/**
 * Reads files handed to us by the system picker, the camera or another app (`content://` URIs)
 * and copies them into app-private storage with type and size checks. Blocking: call on IO.
 */
@Singleton
class ContentSource @Inject constructor(
    @param:ApplicationContext private val context: Context,
) {
    private val resolver: ContentResolver get() = context.contentResolver

    /**
     * Reads display name, MIME type and size, and rejects unsupported or too-large files.
     *
     * Only `content://` is accepted: a `file://` URI could point at this app's own private
     * files (database, other documents) and is not something the picker or share sheet sends.
     */
    fun inspect(uri: Uri): SourceInfo {
        val fallbackName = uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() } ?: UNKNOWN_NAME
        if (uri.scheme != ContentResolver.SCHEME_CONTENT) throw FileImportException.Unreadable(fallbackName)

        var displayName: String? = null
        var size: Long? = null
        try {
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        val sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE)
                        if (nameIndex >= 0 && !cursor.isNull(nameIndex)) displayName = cursor.getString(nameIndex)
                        if (sizeIndex >= 0 && !cursor.isNull(sizeIndex)) size = cursor.getLong(sizeIndex)
                    }
                }
        } catch (e: Exception) {
            // Some providers do not support query(); the copy below still enforces the limit.
            if (e is SecurityException) throw FileImportException.Unreadable(fallbackName, e)
        }

        val name = sanitizeDisplayName(displayName) ?: fallbackName
        val reportedType = try {
            resolver.getType(uri)
        } catch (e: SecurityException) {
            throw FileImportException.Unreadable(name, e)
        }
        val mimeType = MimeTypes.normalize(reportedType, name)
        if (mimeType == null || !MimeTypes.isSupported(mimeType)) {
            // Without a read grant providers often just return no type: say "can't read" then,
            // not "wrong type".
            if (mimeType == null && !canOpen(uri)) throw FileImportException.Unreadable(name)
            throw FileImportException.UnsupportedType(name, mimeType)
        }
        val knownSize = size?.takeIf { it >= 0 }
        if (knownSize != null && knownSize > FileLimits.MAX_IMPORT_BYTES) {
            throw FileImportException.TooLarge(name, FileLimits.MAX_IMPORT_BYTES)
        }
        return SourceInfo(displayName = name, mimeType = mimeType, reportedSize = knownSize)
    }

    private fun canOpen(uri: Uri): Boolean = try {
        resolver.openAssetFileDescriptor(uri, "r")?.use { true } ?: false
    } catch (_: Exception) {
        false
    }

    /**
     * Copies [uri] into [target] through a temporary `.part` file, so a failed or oversized copy
     * never leaves a half-written file behind. Used for staging (plain copies in `cacheDir`).
     */
    fun copyTo(uri: Uri, target: File, displayName: String) {
        target.parentFile?.mkdirs()
        val part = File(target.parentFile, target.name + PART_SUFFIX)
        try {
            part.outputStream().use { sink ->
                copy(uri, displayName, sink)
                sink.fd.sync()
            }
            if (!part.renameTo(target)) throw FileImportException.Unreadable(displayName)
        } catch (e: FileImportException) {
            part.delete()
            throw e
        } catch (e: Exception) {
            part.delete()
            throw FileImportException.Unreadable(displayName, e)
        }
    }

    /**
     * Streams [uri] into [sink] (which may encrypt, see `FileStore`). Enforces the size limit
     * while reading, because the reported size can be missing or wrong. Does not close [sink].
     * Returns the number of bytes copied.
     * @throws FileImportException
     */
    fun copy(uri: Uri, displayName: String, sink: OutputStream): Long {
        try {
            val input = resolver.openInputStream(uri) ?: throw FileImportException.Unreadable(displayName)
            input.use { source ->
                val buffer = ByteArray(BUFFER_SIZE)
                var total = 0L
                while (true) {
                    val read = source.read(buffer)
                    if (read < 0) break
                    total += read
                    if (total > FileLimits.MAX_IMPORT_BYTES) {
                        throw FileImportException.TooLarge(displayName, FileLimits.MAX_IMPORT_BYTES)
                    }
                    sink.write(buffer, 0, read)
                }
                return total
            }
        } catch (e: FileImportException) {
            throw e
        } catch (e: Exception) {
            // IOException, SecurityException (grant revoked), IllegalArgumentException ...
            throw FileImportException.Unreadable(displayName, e)
        }
    }

    companion object {
        const val UNKNOWN_NAME = "file"
        private const val PART_SUFFIX = ".part"
        private const val BUFFER_SIZE = 64 * 1024
        private const val MAX_NAME_LENGTH = 120

        /** Keeps names printable and short; never used as a path (stored files use UUID names). */
        fun sanitizeDisplayName(name: String?): String? =
            name?.replace(Regex("[\\p{Cntrl}/\\\\]"), "_")
                ?.trim()
                ?.take(MAX_NAME_LENGTH)
                ?.takeIf { it.isNotEmpty() }
    }
}
