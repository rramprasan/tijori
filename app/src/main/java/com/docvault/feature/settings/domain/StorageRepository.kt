package com.docvault.feature.settings.domain

/** Space Tijori uses on the phone, in bytes (Settings → Storage). */
data class StorageUsage(
    /** The encrypted database (with its journal files): document details, reminders, categories. */
    val databaseBytes: Long,
    /** The encrypted document files in the vault. */
    val filesBytes: Long,
    /** Cached PDF thumbnails (safe to delete; rebuilt when shown). */
    val thumbnailBytes: Long,
) {
    val totalBytes: Long get() = databaseBytes + filesBytes + thumbnailBytes
}

interface StorageRepository {

    suspend fun usage(): StorageUsage

    /** Deletes cached thumbnails; they are rendered again when next shown. */
    suspend fun clearThumbnailCache()
}
