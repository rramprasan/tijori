package com.docvault.core.files

import java.io.File

/**
 * A file that is already copied into app-private staging (camera photo, picked or shared file)
 * but not attached to a document yet. It becomes an attachment via `FileStore.importPending`.
 *
 * Staging lives in `cacheDir`, so pending files are temporary by design.
 */
data class PendingFile(
    val id: String,
    val displayName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val file: File,
) {
    val isPdf: Boolean get() = MimeTypes.isPdf(mimeType)
    val isImage: Boolean get() = MimeTypes.isImage(mimeType)
}

/** Where the camera app should write a photo: a FileProvider [uri] for [path] (absolute). */
data class CameraTarget(val path: String, val uri: android.net.Uri)
