package com.docvault.feature.settings.data

import android.content.Context
import com.docvault.core.database.AppDatabase
import com.docvault.core.files.FileStore
import com.docvault.feature.settings.domain.StorageRepository
import com.docvault.feature.settings.domain.StorageUsage
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class StorageRepositoryImpl @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val fileStore: FileStore,
) : StorageRepository {

    override suspend fun usage(): StorageUsage = StorageUsage(
        databaseBytes = databaseBytes(),
        filesBytes = fileStore.vaultSizeBytes(),
        thumbnailBytes = fileStore.thumbnailCacheSizeBytes(),
    )

    override suspend fun clearThumbnailCache() = fileStore.clearThumbnailCache()

    /** `docvault.db` plus its `-wal` / `-shm` / `-journal` files. */
    private suspend fun databaseBytes(): Long = withContext(Dispatchers.IO) {
        val db = context.getDatabasePath(AppDatabase.NAME)
        val dir = db.parentFile ?: return@withContext 0L
        dir.listFiles { file: File -> file.isFile && file.name.startsWith(db.name) }
            ?.sumOf { it.length() }
            ?: 0L
    }
}
