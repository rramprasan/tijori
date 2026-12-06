package com.docvault.feature.documents.work

import android.content.Context
import android.util.Log
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.docvault.core.files.FileStore
import com.docvault.core.ocr.TextReader
import com.docvault.feature.documents.data.AttachmentDao
import com.docvault.feature.documents.data.toDomain
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.CancellationException

/**
 * Reads the text of every attachment that hasn't been read yet and stores it for search
 * (section 12, D97). Runs after the update for files already in the vault (once), after new files
 * are saved and after a restore. Everything happens on the device; files are decrypted on the fly.
 *
 * Each file's text is stored as soon as it is read, so a stopped run continues where it left off
 * next time. Files that can't be read get "" and are not tried again.
 */
@HiltWorker
class TextIndexWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted params: WorkerParameters,
    private val attachmentDao: AttachmentDao,
    private val fileStore: FileStore,
    private val textReader: TextReader,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        var read = 0
        while (!isStopped) {
            val batch = attachmentDao.getWithoutText(BATCH_SIZE)
            if (batch.isEmpty()) break
            for (entity in batch) {
                if (isStopped) break
                val attachment = entity.toDomain()
                val text = try {
                    if (fileStore.hasFile(attachment)) {
                        textReader.read(fileStore.resolve(attachment), attachment.mimeType, TextReader.INDEX_PDF_PAGES)
                    } else {
                        ""
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "Could not read attachment ${attachment.id}", e)
                    ""
                }
                attachmentDao.setRecognizedText(attachment.id, normalize(text))
                read++
            }
        }
        if (read > 0) Log.i(TAG, "Read text of $read file(s)")
        return Result.success()
    }

    /** Collapses runs of spaces and caps the size, so one huge file can't bloat the database. */
    private fun normalize(text: String): String =
        text.replace(Regex("[ \t]+"), " ").replace(Regex("\n{3,}"), "\n\n").trim().take(MAX_TEXT_CHARS)

    private companion object {
        const val TAG = "TextIndexWorker"
        const val BATCH_SIZE = 10
        const val MAX_TEXT_CHARS = 100_000
    }
}
