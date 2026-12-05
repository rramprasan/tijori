package com.docvault.core.files

import android.os.ParcelFileDescriptor
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.decode.DataSource
import coil3.decode.ImageSource
import coil3.fetch.FetchResult
import coil3.fetch.Fetcher
import coil3.fetch.SourceFetchResult
import coil3.key.Keyer
import coil3.request.Options
import com.docvault.feature.documents.domain.Attachment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okio.FileSystem
import okio.Path.Companion.toOkioPath
import okio.buffer
import okio.source
import java.io.File
import java.io.InputStream
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Coil fetchers so the UI can pass an [Attachment] or [PendingFile] straight to `AsyncImage`
 * without knowing where files live. Images load from the stored file; PDFs load the page-1
 * thumbnail from [ThumbnailGenerator]. Vault files and thumbnails are encrypted, so they are
 * handed to Coil as decrypting streams (nothing plain is written; Coil's disk cache is off).
 */
private fun streamResult(open: () -> InputStream, mimeType: String): FetchResult = SourceFetchResult(
    source = ImageSource(source = open().source().buffer(), fileSystem = FileSystem.SYSTEM),
    mimeType = mimeType,
    dataSource = DataSource.DISK,
)

private fun fileResult(file: File, mimeType: String): FetchResult = SourceFetchResult(
    source = ImageSource(file = file.toOkioPath(), fileSystem = FileSystem.SYSTEM),
    mimeType = mimeType,
    dataSource = DataSource.DISK,
)

class AttachmentFetcher(
    private val attachment: Attachment,
    private val fileStore: FileStore,
    private val thumbnails: ThumbnailGenerator,
) : Fetcher {
    override suspend fun fetch(): FetchResult = withContext(Dispatchers.IO) {
        if (MimeTypes.isPdf(attachment.mimeType)) {
            val thumbnail = fileStore.pdfThumbnail(attachment)
            streamResult({ thumbnails.openThumbnail(thumbnail) }, MimeTypes.PNG)
        } else {
            streamResult({ fileStore.openInputStream(attachment) }, attachment.mimeType)
        }
    }

    class Factory @Inject constructor(
        private val fileStore: FileStore,
        private val thumbnails: ThumbnailGenerator,
    ) : Fetcher.Factory<Attachment> {
        override fun create(data: Attachment, options: Options, imageLoader: ImageLoader): Fetcher =
            AttachmentFetcher(data, fileStore, thumbnails)
    }
}

/** Staged files are still plain (they live in `cacheDir` only until saved); their PDF thumbnails are encrypted. */
class PendingFileFetcher(
    private val pending: PendingFile,
    private val thumbnails: ThumbnailGenerator,
) : Fetcher {
    override suspend fun fetch(): FetchResult = withContext(Dispatchers.IO) {
        if (pending.isPdf) {
            val thumbnail = thumbnails.pdfThumbnail(ThumbnailGenerator.keyForPending(pending.id)) {
                ParcelFileDescriptor.open(pending.file, ParcelFileDescriptor.MODE_READ_ONLY)
            }
            streamResult({ thumbnails.openThumbnail(thumbnail) }, MimeTypes.PNG)
        } else {
            fileResult(pending.file, pending.mimeType)
        }
    }

    class Factory @Inject constructor(
        private val thumbnails: ThumbnailGenerator,
    ) : Fetcher.Factory<PendingFile> {
        override fun create(data: PendingFile, options: Options, imageLoader: ImageLoader): Fetcher =
            PendingFileFetcher(data, thumbnails)
    }
}

/** Memory-cache keys: stored paths and staging ids are unique and never reused. */
private class AttachmentKeyer : Keyer<Attachment> {
    override fun key(data: Attachment, options: Options): String = "attachment:${data.storedPath}"
}

private class PendingFileKeyer : Keyer<PendingFile> {
    override fun key(data: PendingFile, options: Options): String = "pending:${data.id}"
}

/** Builds the app-wide Coil [ImageLoader] (see `DocVaultApp`). */
@Singleton
class VaultImageLoaderFactory @Inject constructor(
    private val attachmentFetcherFactory: AttachmentFetcher.Factory,
    private val pendingFileFetcherFactory: PendingFileFetcher.Factory,
) {
    fun create(context: PlatformContext): ImageLoader =
        ImageLoader.Builder(context)
            .components {
                add(attachmentFetcherFactory)
                add(AttachmentKeyer())
                add(pendingFileFetcherFactory)
                add(PendingFileKeyer())
            }
            // No disk cache: decoded document images must not pile up outside the vault.
            .diskCache(null)
            .build()
}
