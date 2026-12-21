package com.docvault.feature.backup.data

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.util.Log
import androidx.room.withTransaction
import com.docvault.BuildConfig
import com.docvault.core.database.AppDatabase
import com.docvault.core.files.FileStore
import com.docvault.core.files.MimeTypes
import com.docvault.feature.backup.domain.BackupError
import com.docvault.feature.backup.domain.BackupException
import com.docvault.feature.backup.domain.BackupResult
import com.docvault.feature.cards.data.CardDao
import com.docvault.feature.cards.data.CardDetailsEntity
import com.docvault.feature.categories.data.CategoryDao
import com.docvault.feature.categories.data.CategoryEntity
import com.docvault.feature.documents.data.AttachmentDao
import com.docvault.feature.documents.data.AttachmentEntity
import com.docvault.feature.documents.data.DocumentDao
import com.docvault.feature.documents.data.DocumentEntity
import com.docvault.feature.documents.data.toDomain
import com.docvault.feature.money.data.BudgetDao
import com.docvault.feature.money.data.BudgetEntity
import com.docvault.feature.money.data.CardBillDao
import com.docvault.feature.money.data.CardBillingEntity
import com.docvault.feature.money.data.CardStatementEntity
import com.docvault.feature.money.data.CommitmentDao
import com.docvault.feature.money.data.CommitmentEntity
import com.docvault.feature.money.data.CommitmentSkipEntity
import com.docvault.feature.money.data.DebtDao
import com.docvault.feature.money.data.DebtEntity
import com.docvault.feature.money.data.LoanDao
import com.docvault.feature.money.data.LoanDetailsEntity
import com.docvault.feature.money.data.LoanEventEntity
import com.docvault.feature.money.data.MoneyAccountDao
import com.docvault.feature.money.data.MoneyAccountEntity
import com.docvault.feature.money.data.MoneyCategoryDao
import com.docvault.feature.money.data.MoneyCategoryEntity
import com.docvault.feature.money.data.MoneyTransactionDao
import com.docvault.feature.money.data.MoneyTransactionEntity
import com.docvault.feature.people.data.PersonDao
import com.docvault.feature.people.data.PersonEntity
import com.docvault.feature.reminders.data.ReminderDao
import com.docvault.feature.reminders.data.ReminderEntity
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.BufferedOutputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.OutputStream
import java.time.Instant
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.coroutineContext

/**
 * Writes a backup (see [BackupFormat]) into a file the user picked. Rows are read in one
 * transaction (a consistent snapshot); files are decrypted from the vault and streamed into the
 * zip, so memory use doesn't grow with backup size. A file that can't be read is left out and
 * listed in `skipped.json` instead of failing the whole backup.
 */
@Singleton
class BackupExporter @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val database: AppDatabase,
    private val categoryDao: CategoryDao,
    private val documentDao: DocumentDao,
    private val attachmentDao: AttachmentDao,
    private val reminderDao: ReminderDao,
    private val personDao: PersonDao,
    private val cardDao: CardDao,
    private val moneyAccountDao: MoneyAccountDao,
    private val moneyCategoryDao: MoneyCategoryDao,
    private val moneyTransactionDao: MoneyTransactionDao,
    private val commitmentDao: CommitmentDao,
    private val loanDao: LoanDao,
    private val cardBillDao: CardBillDao,
    private val budgetDao: BudgetDao,
    private val debtDao: DebtDao,
    private val fileStore: FileStore,
    private val cipher: BackupCipher,
) {

    /**
     * Writes the backup to [target], encrypted when [password] is given. [onProgress] gets
     * (bytes of files written, total bytes). On any failure the half-written file is deleted.
     * [cardNumbers] (document id -> digits) are the full card numbers, read after a fingerprint
     * or PIN; they are written only into an encrypted backup (section 13, Q2) and not wiped here.
     * @throws BackupException WRITE_FAILED if the target can't be written.
     */
    suspend fun export(
        target: Uri,
        password: CharArray?,
        cardNumbers: Map<Long, CharArray>?,
        onProgress: (done: Long, total: Long) -> Unit,
    ): BackupResult = withContext(Dispatchers.IO) {
        try {
            write(target, password, cardNumbers.takeIf { password != null }.orEmpty(), onProgress)
        } catch (e: Throwable) {
            withContext(NonCancellable) { discard(target) }
            when (e) {
                is CancellationException, is BackupException -> throw e
                is IOException -> throw BackupException(BackupError.WRITE_FAILED, e)
                else -> throw e
            }
        }
    }

    /** Deletes [target] (a file created by the picker). Best effort: not every provider allows it. */
    suspend fun discard(target: Uri) = withContext(Dispatchers.IO) {
        try {
            DocumentsContract.deleteDocument(context.contentResolver, target)
        } catch (e: Exception) {
            Log.w(TAG, "Could not delete the unfinished backup file", e)
        }
        Unit
    }

    private suspend fun write(
        target: Uri,
        password: CharArray?,
        cardNumbers: Map<Long, CharArray>,
        onProgress: (Long, Long) -> Unit,
    ): BackupResult {
        val snapshot = database.withTransaction {
            Snapshot(
                categories = categoryDao.getAll(),
                people = personDao.getAll(),
                documents = documentDao.getAll(),
                attachments = attachmentDao.getAll(),
                reminders = reminderDao.getAll(),
                cards = cardDao.getAll(),
                moneyAccounts = moneyAccountDao.getAll(),
                moneyCategories = moneyCategoryDao.getAll(),
                moneyTransactions = moneyTransactionDao.getAll(),
                commitments = commitmentDao.getAll(),
                commitmentSkips = commitmentDao.getAllSkips(),
                loans = loanDao.getAll(),
                loanEvents = loanDao.getAllEvents(),
                cardBilling = cardBillDao.getAllBilling(),
                cardStatements = cardBillDao.getAllStatements(),
                budgets = budgetDao.getAll(),
                debts = debtDao.getAll(),
            )
        }
        val databaseVersion = database.openHelper.readableDatabase.version
        val (present, missing) = snapshot.attachments.partition { fileStore.hasFile(it.toDomain()) }
        if (missing.isNotEmpty()) Log.w(TAG, "${missing.size} attachment files are missing and left out")
        val entryNames = present.associate {
            it.id to BackupFormat.fileEntryName(it.id, MimeTypes.extensionFor(it.mimeType, it.displayName))
        }
        val totalBytes = present.sumOf { it.sizeBytes }

        val manifest = BackupManifest(
            format = BackupFormat.FORMAT,
            formatVersion = BackupFormat.FORMAT_VERSION,
            appVersionName = BuildConfig.VERSION_NAME,
            appVersionCode = BuildConfig.VERSION_CODE,
            databaseVersion = databaseVersion,
            createdAt = Instant.now().toString(),
            categoryCount = snapshot.categories.size,
            documentCount = snapshot.documents.size,
            attachmentCount = present.size,
            reminderCount = snapshot.reminders.size,
            personCount = snapshot.people.size,
            cardCount = snapshot.cards.size,
            moneyTransactionCount = snapshot.moneyTransactions.size,
            commitmentCount = snapshot.commitments.size,
            loanCount = snapshot.loans.size,
            budgetCount = snapshot.budgets.size,
            debtCount = snapshot.debts.size,
            fileBytes = totalBytes,
        )
        val skippedDues = snapshot.commitmentSkips.groupBy({ it.commitmentId }, { it.dueDate })
        val loanEvents = snapshot.loanEvents.groupBy { it.loanDocumentId }
        val cardBilling = snapshot.cardBilling.associateBy { it.cardDocumentId }
        val cardStatements = snapshot.cardStatements.groupBy { it.cardDocumentId }
        val data = BackupData(
            categories = snapshot.categories.map { it.toBackup() },
            people = snapshot.people.map { it.toBackup() },
            documents = snapshot.documents.map { it.toBackup() },
            attachments = present.map { it.toBackup(entryNames.getValue(it.id)) },
            reminders = snapshot.reminders.map { it.toBackup() },
            // The JSON holds plain digits only inside the encrypted zip (password backups).
            cards = snapshot.cards.map {
                it.toBackup(cardNumbers[it.documentId], cardBilling[it.documentId], cardStatements[it.documentId].orEmpty())
            },
            moneyAccounts = snapshot.moneyAccounts.map { it.toBackup() },
            moneyCategories = snapshot.moneyCategories.map { it.toBackup() },
            moneyTransactions = snapshot.moneyTransactions.map { it.toBackup() },
            commitments = snapshot.commitments.map { it.toBackup(skippedDues[it.id].orEmpty()) },
            loans = snapshot.loans.map { it.toBackup(loanEvents[it.documentId].orEmpty()) },
            budgets = snapshot.budgets.map { it.toBackup() },
            // Oldest first, so a Replace gives them back in the order they were made.
            debts = snapshot.debts.sortedBy { it.id }.map { it.toBackup() },
        )

        val skipped = mutableListOf<Long>()
        var written = 0L
        openOutput(target).use { raw ->
            val buffered = BufferedOutputStream(raw, BUFFER_SIZE)
            val encrypting = password?.let { cipher.encryptingStream(buffered, it) }
            val zip = ZipOutputStream(encrypting ?: buffered)
            zip.writeText(BackupFormat.MANIFEST_ENTRY, BackupFormat.json.encodeToString(BackupManifest.serializer(), manifest))
            zip.writeText(BackupFormat.DATA_ENTRY, BackupFormat.json.encodeToString(BackupData.serializer(), data))
            // PDFs and photos are compressed already: deflate them quickly rather than well.
            zip.setLevel(Deflater.BEST_SPEED)
            onProgress(0, totalBytes)
            for (attachment in present) {
                coroutineContext.ensureActive()
                zip.putNextEntry(ZipEntry(entryNames.getValue(attachment.id)))
                val complete = copyFile(attachment, zip) { count ->
                    written += count
                    onProgress(written, totalBytes)
                }
                zip.closeEntry()
                if (!complete) skipped += attachment.id
            }
            if (skipped.isNotEmpty()) {
                zip.setLevel(Deflater.DEFAULT_COMPRESSION)
                zip.writeText(
                    BackupFormat.SKIPPED_ENTRY,
                    BackupFormat.json.encodeToString(BackupSkipped.serializer(), BackupSkipped(skipped)),
                )
            }
            zip.finish()
            encrypting?.finish()
            buffered.flush()
            (raw as? FileOutputStream)?.let { runCatching { it.fd.sync() } }
            zip.close()
        }
        return BackupResult(
            documents = snapshot.documents.size,
            files = present.size - skipped.size,
            skippedFiles = missing.size + skipped.size,
            transactions = snapshot.moneyTransactions.size,
            commitments = snapshot.commitments.size,
            loans = snapshot.loans.size,
        )
    }

    /** "wt" truncates a file being overwritten; some providers only know "w". */
    private fun openOutput(target: Uri): OutputStream {
        val resolver = context.contentResolver
        return try {
            resolver.openOutputStream(target, "wt")
        } catch (_: Exception) {
            try {
                resolver.openOutputStream(target, "w")
            } catch (e: Exception) {
                throw BackupException(BackupError.WRITE_FAILED, e)
            }
        } ?: throw BackupException(BackupError.WRITE_FAILED)
    }

    /**
     * Streams the decrypted file of [attachment] into [out]. Returns false if the vault file
     * couldn't be read (the entry is then incomplete and listed as skipped). Write errors are thrown.
     */
    private fun copyFile(attachment: AttachmentEntity, out: OutputStream, onBytes: (Int) -> Unit): Boolean {
        val input = try {
            fileStore.openInputStream(attachment.toDomain())
        } catch (e: Exception) {
            Log.w(TAG, "Could not open attachment ${attachment.id}", e)
            return false
        }
        input.use {
            val buffer = ByteArray(BUFFER_SIZE)
            while (true) {
                val read = try {
                    input.read(buffer)
                } catch (e: IOException) {
                    Log.w(TAG, "Could not read attachment ${attachment.id}", e)
                    return false
                }
                if (read < 0) return true
                out.write(buffer, 0, read)
                onBytes(read)
            }
        }
    }

    private fun ZipOutputStream.writeText(name: String, text: String) {
        putNextEntry(ZipEntry(name))
        write(text.toByteArray(Charsets.UTF_8))
        closeEntry()
    }

    private class Snapshot(
        val categories: List<CategoryEntity>,
        val people: List<PersonEntity>,
        val documents: List<DocumentEntity>,
        val attachments: List<AttachmentEntity>,
        val reminders: List<ReminderEntity>,
        val cards: List<CardDetailsEntity>,
        val moneyAccounts: List<MoneyAccountEntity>,
        val moneyCategories: List<MoneyCategoryEntity>,
        val moneyTransactions: List<MoneyTransactionEntity>,
        val commitments: List<CommitmentEntity>,
        val commitmentSkips: List<CommitmentSkipEntity>,
        val loans: List<LoanDetailsEntity>,
        val loanEvents: List<LoanEventEntity>,
        val cardBilling: List<CardBillingEntity>,
        val cardStatements: List<CardStatementEntity>,
        val budgets: List<BudgetEntity>,
        val debts: List<DebtEntity>,
    )

    private companion object {
        const val TAG = "BackupExporter"
        const val BUFFER_SIZE = 64 * 1024
    }
}
