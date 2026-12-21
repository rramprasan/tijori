package com.docvault.feature.backup.data

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.room.withTransaction
import com.docvault.R
import com.docvault.core.database.AppDatabase
import com.docvault.core.files.FileStore
import com.docvault.core.files.MimeTypes
import com.docvault.feature.backup.domain.BackupError
import com.docvault.feature.backup.domain.BackupException
import com.docvault.feature.backup.domain.BackupResult
import com.docvault.feature.backup.domain.BackupSummary
import com.docvault.feature.backup.domain.RestoreMode
import com.docvault.core.security.CardNumberCipher
import com.docvault.core.util.CardNumberFormat
import com.docvault.feature.cards.data.CardDao
import com.docvault.feature.cards.domain.CardBillDates
import com.docvault.feature.cards.domain.CardRepository
import com.docvault.feature.categories.data.CategoryDao
import com.docvault.feature.categories.data.CategoryEntity
import com.docvault.feature.categories.data.DefaultCategories
import com.docvault.feature.categories.domain.Category
import com.docvault.feature.documents.data.AttachmentDao
import com.docvault.feature.documents.data.AttachmentEntity
import com.docvault.feature.documents.data.DocumentDao
import com.docvault.feature.documents.data.DocumentEntity
import com.docvault.feature.money.data.BudgetDao
import com.docvault.feature.money.data.CardBillDao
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
import com.docvault.feature.money.data.MoneyDefaults
import com.docvault.feature.money.data.MoneyTransactionDao
import com.docvault.feature.money.data.MoneyTransactionEntity
import com.docvault.feature.money.domain.AccountType
import com.docvault.feature.money.domain.CommitmentFrequency
import com.docvault.feature.money.domain.DebtDirection
import com.docvault.feature.money.domain.LoanEventKind
import com.docvault.feature.money.domain.MoneyKind
import com.docvault.feature.money.domain.TransactionKind
import com.docvault.feature.people.data.PersonDao
import com.docvault.feature.people.data.PersonEntity
import com.docvault.feature.reminders.data.ReminderDao
import com.docvault.feature.reminders.data.ReminderEntity
import com.docvault.feature.reminders.data.ReminderScheduler
import com.docvault.feature.reminders.domain.ReminderDefaults
import com.docvault.feature.reminders.data.toDomain
import com.docvault.feature.reminders.domain.ReminderRepeat
import com.docvault.feature.reminders.domain.ReminderType
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.SerializationException
import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeParseException
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipException
import java.util.zip.ZipInputStream
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.coroutineContext

/**
 * Restores a backup written by [BackupExporter].
 *
 * 1. Read and check the manifest and `data.json`; check there is room for the files.
 * 2. Encrypt every file into a staging folder next to the vault (with this device's key).
 * 3. One database transaction: (Replace) delete current documents, custom categories and family
 *    members (and all of Money), map categories and family members, insert documents /
 *    attachments / reminders / cards / money with new ids, and move each staged
 *    file into `vault/<newDocumentId>/` (a rename). If anything fails the transaction rolls back
 *    and the moved files are deleted again, so the app is left as it was.
 * 4. (Replace) delete the old documents' vault folders and thumbnails.
 *
 * Ids are AUTOINCREMENT, so restored documents never reuse an old id (no clash with old folders).
 */
@Singleton
class BackupImporter @Inject constructor(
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
    private val cardRepository: CardRepository,
    private val cardCipher: CardNumberCipher,
    private val reminderScheduler: ReminderScheduler,
    private val fileStore: FileStore,
    private val cipher: BackupCipher,
) {

    /** Checks the file and password and returns what it contains. */
    suspend fun inspect(source: Uri, password: CharArray?): BackupSummary = withContext(Dispatchers.IO) {
        openZip(source, password).use { opened ->
            val manifest = translateErrors(opened.encrypted, firstEntry = true) { readManifest(opened.zip) }
            BackupSummary(
                createdAt = parseOrDamaged { Instant.parse(manifest.createdAt) },
                appVersion = manifest.appVersionName,
                documentCount = manifest.documentCount,
                fileCount = manifest.attachmentCount,
                categoryCount = manifest.categoryCount,
                reminderCount = manifest.reminderCount,
                transactionCount = manifest.moneyTransactionCount,
                commitmentCount = manifest.commitmentCount,
                loanCount = manifest.loanCount,
                encrypted = opened.encrypted,
            )
        }
    }

    /**
     * Restores [source]. [onProgress] gets (file bytes staged, total) while files are read;
     * [onSaving] is called once the data is being written.
     */
    suspend fun restore(
        source: Uri,
        password: CharArray?,
        mode: RestoreMode,
        onProgress: (done: Long, total: Long) -> Unit,
        onSaving: () -> Unit,
    ): BackupResult = withContext(Dispatchers.IO) {
        val stagingDir = try {
            fileStore.newRestoreStagingDir()
        } catch (e: IOException) {
            throw BackupException(BackupError.NOT_ENOUGH_SPACE, e)
        }
        try {
            val content = openZip(source, password).use { opened ->
                translateErrors(opened.encrypted, firstEntry = false) { readContent(opened.zip, stagingDir, onProgress) }
            }
            onSaving()
            write(content, mode)
        } finally {
            withContext(NonCancellable) { fileStore.deleteRestoreStaging(stagingDir) }
        }
    }

    // --- Reading ---

    private class OpenedZip(val zip: ZipInputStream, val encrypted: Boolean) : Closeable {
        override fun close() = zip.close()
    }

    private class Content(
        val data: BackupData,
        /** Staged files by backup attachment id. */
        val staged: Map<Long, FileStore.StagedVaultFile>,
    )

    private fun openZip(source: Uri, password: CharArray?): OpenedZip {
        val raw: InputStream = try {
            context.contentResolver.openInputStream(source)
        } catch (e: Exception) {
            throw BackupException(BackupError.UNREADABLE, e)
        } ?: throw BackupException(BackupError.UNREADABLE)
        try {
            val opened = cipher.open(raw, password)
            return OpenedZip(ZipInputStream(opened.input), opened.encrypted)
        } catch (e: Exception) {
            raw.close()
            throw when (e) {
                is BackupException -> e
                is IOException -> BackupException(BackupError.UNREADABLE, e)
                else -> BackupException(BackupError.UNKNOWN, e)
            }
        }
    }

    /** Turns zip / JSON / stream errors into [BackupException]s. */
    private inline fun <T> translateErrors(encrypted: Boolean, firstEntry: Boolean, block: () -> T): T = try {
        block()
    } catch (e: BackupException) {
        throw e
    } catch (e: CancellationException) {
        throw e
    } catch (e: ZipException) {
        // Garbage at the start of a plain file: it simply isn't a backup.
        throw BackupException(if (firstEntry && !encrypted) BackupError.NOT_A_BACKUP else BackupError.DAMAGED, e)
    } catch (e: SerializationException) {
        throw BackupException(if (firstEntry) BackupError.NOT_A_BACKUP else BackupError.DAMAGED, e)
    } catch (e: IllegalArgumentException) {
        throw BackupException(BackupError.DAMAGED, e)
    } catch (e: IOException) {
        throw BackupException(BackupError.DAMAGED, e)
    }

    private fun readManifest(zip: ZipInputStream): BackupManifest {
        val entry = zip.nextEntry ?: throw BackupException(BackupError.NOT_A_BACKUP)
        if (entry.name != BackupFormat.MANIFEST_ENTRY) throw BackupException(BackupError.NOT_A_BACKUP)
        val manifest = zip.readJson(BackupManifest.serializer())
        if (manifest.format != BackupFormat.FORMAT) throw BackupException(BackupError.NOT_A_BACKUP)
        if (manifest.formatVersion > BackupFormat.FORMAT_VERSION) throw BackupException(BackupError.NEWER_VERSION)
        return manifest
    }

    private suspend fun readContent(
        zip: ZipInputStream,
        stagingDir: File,
        onProgress: (Long, Long) -> Unit,
    ): Content {
        val manifest = readManifest(zip)
        if (stagingDir.usableSpace < manifest.fileBytes + SPACE_MARGIN_BYTES) {
            throw BackupException(BackupError.NOT_ENOUGH_SPACE)
        }
        val dataEntry = zip.nextEntry ?: throw BackupException(BackupError.DAMAGED)
        if (dataEntry.name != BackupFormat.DATA_ENTRY) throw BackupException(BackupError.DAMAGED)
        val data = zip.readJson(BackupData.serializer())

        val byEntry = data.attachments
            .filter { it.file.startsWith(BackupFormat.FILES_PREFIX) && MimeTypes.isSupported(it.mimeType) }
            .associateBy { it.file }
        val total = byEntry.values.sumOf { it.sizeBytes.coerceAtLeast(0) }
        val staged = HashMap<Long, FileStore.StagedVaultFile>()
        var skipped = emptySet<Long>()
        var done = 0L
        onProgress(0, total)
        while (true) {
            coroutineContext.ensureActive()
            val entry: ZipEntry = zip.nextEntry ?: break
            if (entry.isDirectory) continue
            if (entry.name == BackupFormat.SKIPPED_ENTRY) {
                skipped = zip.readJson(BackupSkipped.serializer()).attachmentIds.toSet()
                continue
            }
            val attachment = byEntry[entry.name] ?: continue
            if (attachment.id in staged) continue
            staged[attachment.id] = try {
                fileStore.stageEncrypted(stagingDir, zip, attachment.sizeBytes + SIZE_SLACK_BYTES) { count ->
                    done += count
                    onProgress(done, total)
                }
            } catch (e: IOException) {
                if (e is BackupException) throw e
                val full = stagingDir.usableSpace < SPACE_MARGIN_BYTES
                throw BackupException(if (full) BackupError.NOT_ENOUGH_SPACE else BackupError.DAMAGED, e)
            }
        }
        // Files the backup itself couldn't read completely: their entries are incomplete.
        skipped.forEach { id -> staged.remove(id)?.file?.delete() }
        return Content(data, staged)
    }

    private fun <T> ZipInputStream.readJson(deserializer: DeserializationStrategy<T>): T {
        val bytes = ByteArrayOutputStream()
        val buffer = ByteArray(BUFFER_SIZE)
        while (true) {
            val read = read(buffer)
            if (read < 0) break
            bytes.write(buffer, 0, read)
            if (bytes.size() > BackupFormat.MAX_JSON_BYTES) throw BackupException(BackupError.DAMAGED)
        }
        return BackupFormat.json.decodeFromString(deserializer, bytes.toString(Charsets.UTF_8.name()))
    }

    // --- Writing ---

    private suspend fun write(content: Content, mode: RestoreMode): BackupResult {
        val data = content.data
        val today = LocalDate.now()
        // Section 13: full numbers (password backups) are sealed with this phone's key before the
        // transaction; sealing needs no fingerprint. A removed screen lock is noticed first.
        if (data.cards.any { it.number != null }) cardRepository.checkKey()
        val sealedNumbers = data.cards.associate { it.documentId to it.number?.let { number -> sealNumber(number, it.last4) } }
        val backupCards = data.cards.associateBy { it.documentId }
        val backupLoans = data.loans.associateBy { it.documentId }
        val moved = mutableListOf<String>()
        var oldDocumentIds: List<Long> = emptyList()
        val result = try {
            database.withTransaction {
                if (mode == RestoreMode.REPLACE) {
                    oldDocumentIds = documentDao.getAllIds()
                    // Money first (section 17): its rows point at documents, people and each other.
                    moneyTransactionDao.deleteAll()
                    commitmentDao.deleteAll() // Skipped dues go by cascade.
                    moneyAccountDao.deleteAll()
                    moneyCategoryDao.deleteAll() // Budgets go by cascade.
                    debtDao.deleteAll()
                    documentDao.deleteAll() // Attachments, reminders, cards (with their statements) and loans go by cascade.
                    categoryDao.deleteCustom()
                    personDao.deleteAll()
                }
                val categories = if (mode == RestoreMode.REPLACE) {
                    replaceCategories(data.categories)
                } else {
                    mergeCategories(data.categories)
                }
                // Section 14: format 1 backups have no people; their documents get no one.
                val people = if (mode == RestoreMode.REPLACE) replacePeople(data.people) else mergePeople(data.people)

                // Exact duplicates (merge): same title + reference number + category as a document
                // that was here before the restore; for cards, the same bank + last 4 + expiry. Two
                // loans must also be the same loan: "Home loan" of two banks stays two.
                // Each maps to the document already here, so money records can still link to it.
                val existingKeys = HashMap<DuplicateKey, MutableList<DocumentEntity>>()
                val existingLoans = HashMap<Long, LoanDetailsEntity>()
                val existingCards = HashMap<CardKey, Long>()
                if (mode == RestoreMode.MERGE) {
                    val existing = documentDao.getAll()
                    existing.forEach {
                        existingKeys.getOrPut(DuplicateKey(it.title, it.referenceNumber, it.categoryId), ::mutableListOf) += it
                    }
                    loanDao.getAll().associateByTo(existingLoans) { it.documentId }
                    val providers = existing.associate { it.id to it.provider }
                    cardDao.getAll().forEach {
                        existingCards.putIfAbsent(CardKey.of(providers[it.documentId], it.last4, it.expiryMonth, it.expiryYear), it.documentId)
                    }
                }
                val documentIds = HashMap<Long, Long>() // backup id -> new id
                val duplicateIds = HashMap<Long, Long>() // backup id -> the same document already here (merge)
                val expiryDates = HashMap<Long, LocalDate?>() // new id -> expiry date
                var duplicates = 0
                for (document in data.documents) {
                    if (document.id in documentIds) continue
                    val categoryId = categories.ids[document.categoryId] ?: Category.OTHER_ID
                    val personId = document.personId?.let(people::get)
                    val entity = parseOrDamaged { document.toEntity(categoryId, personId) }
                    val card = backupCards[document.id]
                    val duplicateOf = if (card != null) {
                        existingCards[CardKey.of(entity.provider, card.last4, card.expiryMonth, card.expiryYear)]
                    } else {
                        val loan = backupLoans[document.id]
                        existingKeys[DuplicateKey(entity.title, entity.referenceNumber, categoryId)]
                            ?.firstOrNull { isSameLoan(entity, loan, it, existingLoans[it.id]) }?.id
                    }
                    if (duplicateOf != null) {
                        duplicates++
                        duplicateIds[document.id] = duplicateOf
                        continue
                    }
                    val newId = documentDao.insert(entity)
                    documentIds[document.id] = newId
                    expiryDates[newId] = entity.expiryDate
                }

                var files = 0
                var skippedFiles = 0
                for (attachment in data.attachments) {
                    val documentId = documentIds[attachment.documentId] ?: continue
                    val staged = content.staged[attachment.id]
                    if (staged == null) {
                        skippedFiles++
                        continue
                    }
                    val displayName = attachment.displayName.trim().ifEmpty { staged.file.name }
                    val storedPath = fileStore.newStoredPath(documentId, attachment.mimeType, displayName)
                    attachmentDao.insert(
                        AttachmentEntity(
                            documentId = documentId,
                            displayName = displayName,
                            mimeType = attachment.mimeType,
                            storedPath = storedPath,
                            sizeBytes = staged.size,
                            pageCount = attachment.pageCount,
                            createdAt = parseOrDamaged { Instant.parse(attachment.createdAt) },
                        ),
                    )
                    fileStore.moveIntoVault(staged.file, storedPath)
                    moved += storedPath
                    files++
                }

                val billReminders = HashMap<Long, ReminderEntity>() // new document id -> backup's CARD_BILL
                for (reminder in data.reminders) {
                    val documentId = documentIds[reminder.documentId] ?: continue
                    val entity = parseOrDamaged { reminder.toEntityOrNull(documentId) } ?: continue
                    if (entity.type == ReminderType.CARD_BILL) {
                        billReminders.putIfAbsent(documentId, entity)
                        continue
                    }
                    entity.recomputed(expiryDates[documentId], today)?.let { reminderDao.insert(it) }
                }

                for (card in data.cards) {
                    val documentId = documentIds[card.documentId] ?: continue
                    val entity = parseOrDamaged { card.toEntity(documentId, sealedNumbers[card.documentId]) }
                    cardDao.upsert(entity)
                    restoreBillReminder(documentId, entity.dueDay, billReminders[documentId], today)
                }

                val cardBills = restoreCardBills(data.cards, documentIds, duplicateIds)
                val money = restoreMoney(data, mode, people, documentIds, duplicateIds)

                BackupResult(
                    documents = documentIds.size,
                    files = files,
                    skippedFiles = skippedFiles,
                    duplicates = duplicates,
                    categoriesAdded = categories.added,
                    transactions = money.transactions,
                    commitments = money.commitments,
                    loans = money.loans,
                    cardStatements = cardBills,
                    budgets = money.budgets,
                    debts = money.debts,
                )
            }
        } catch (e: Throwable) {
            withContext(NonCancellable) { moved.forEach(fileStore::deleteStoredPath) }
            throw when (e) {
                is BackupException, is CancellationException -> e
                is IOException -> {
                    val full = context.filesDir.usableSpace < SPACE_MARGIN_BYTES
                    BackupException(if (full) BackupError.NOT_ENOUGH_SPACE else BackupError.UNKNOWN, e)
                }
                else -> BackupException(BackupError.UNKNOWN, e)
            }
        }
        // Committed: the old documents' files can go now.
        for (id in oldDocumentIds) {
            try {
                fileStore.deleteAllFor(id)
            } catch (e: Exception) {
                Log.w(TAG, "Could not delete the files of replaced document $id", e)
            }
        }
        return result
    }

    private class CategoryMapping(val ids: Map<Long, Long>, val added: Int)

    private data class DuplicateKey(val title: String, val referenceNumber: String?, val categoryId: Long)

    /**
     * Whether two documents with the same [DuplicateKey] are about the same loan (section 17 part C):
     * the same document, or the same amount borrowed and first EMI. Always true unless both have one.
     */
    private fun isSameLoan(fromBackup: DocumentEntity, loan: BackupLoan?, here: DocumentEntity, loanHere: LoanDetailsEntity?): Boolean =
        loan == null || loanHere == null || fromBackup.createdAt == here.createdAt ||
            (loan.principal == loanHere.principalMinor && loan.firstEmiDate == loanHere.firstEmiDate.toString())

    /** A card already here (section 13): same bank (case and spaces ignored) + last 4 + expiry. */
    private data class CardKey(val bank: String, val last4: String, val expiryMonth: Int, val expiryYear: Int) {
        companion object {
            fun of(provider: String?, last4: String, expiryMonth: Int, expiryYear: Int) =
                CardKey(provider.orEmpty().trim().lowercase(), last4, expiryMonth, expiryYear)
        }
    }

    /**
     * Seals a full number from a password backup with this phone's card key. Null (only the last
     * 4 kept) if it doesn't look like the card's number, the phone has no screen lock, or the
     * Keystore fails. The digits copy is wiped; the JSON string can't be (it goes with [BackupData]).
     */
    private fun sealNumber(number: String, last4: String): ByteArray? {
        val digits = number.filter(Char::isDigit).toCharArray()
        return try {
            val plausible = digits.size in CardNumberFormat.MIN_LENGTH..CardNumberFormat.MAX_LENGTH &&
                String(digits, digits.size - CardNumberFormat.LAST4_LENGTH, CardNumberFormat.LAST4_LENGTH) == last4
            if (plausible) cardCipher.seal(digits) else null
        } catch (e: Exception) {
            Log.w(TAG, "Could not seal a restored card number", e)
            null
        } finally {
            digits.fill('0')
        }
    }

    /**
     * The card's monthly bill reminder (section 13), made from its due day like a saved card's.
     * The backup's row keeps its switch; it also keeps its state when it still points at the
     * coming due date, so a bill already reminded about isn't reminded again.
     */
    private suspend fun restoreBillReminder(documentId: Long, dueDay: Int?, fromBackup: ReminderEntity?, today: LocalDate) {
        if (dueDay != null && fromBackup != null) {
            val nextDue = CardBillDates.nextDueOnOrAfter(today, dueDay)
            val offset = (fromBackup.offsetDays ?: ReminderDefaults.CARD_BILL_DAYS_BEFORE).toLong()
            val due = fromBackup.triggerDate.plusDays(offset)
            val current = fromBackup.offsetDays != null && due >= nextDue &&
                due == CardBillDates.dueIn(YearMonth.from(due), dueDay)
            reminderDao.insert(
                if (current) {
                    fromBackup.copy(repeat = ReminderRepeat.MONTHLY)
                } else {
                    fromBackup.copy(
                        offsetDays = offset.toInt(),
                        triggerDate = nextDue.minusDays(offset),
                        repeat = ReminderRepeat.MONTHLY,
                        lastFiredAt = null,
                    )
                },
            )
        }
        // Applies this phone's "days before" setting (keeping the switch) or adds the row.
        reminderScheduler.syncCardBillReminder(documentId, dueDay, today)
    }

    /**
     * The category here that [category] from the backup stands for, if it is one of the app's own:
     * a seeded one by its fixed id (D12), the Cards category by its `systemKey` (section 13). In a
     * backup from before section 13 (no `systemKey`s), a custom category named like the Cards
     * category here is taken as Cards too ([BuiltIn.styled] false: it keeps this phone's look).
     * Loans (section 17 part C) goes by its `systemKey` too; see [replaceCategories] for older backups.
     */
    private fun builtInFor(category: BackupCategory, defaults: List<CategoryEntity>, legacy: Boolean): BuiltIn? {
        val key = category.systemKey
        val local = when {
            key != null -> defaults.firstOrNull { it.systemKey == key }
            category.isDefault -> defaults.firstOrNull { it.id == category.id && it.systemKey == null }
            else -> null
        }
        if (local != null) return BuiltIn(local, styled = true)
        if (!legacy) return null
        val cards = defaults.firstOrNull { it.systemKey == Category.CARDS_KEY } ?: return null
        return BuiltIn(cards, styled = false).takeIf { category.name.trim().equals(cards.name, ignoreCase = true) }
    }

    private class BuiltIn(val local: CategoryEntity, val styled: Boolean)

    /**
     * Replace: the seeded categories (fixed ids, D12), Cards and Loans take the backup's name, icon,
     * color and order; the backup's own categories are added. Custom categories were already deleted.
     *
     * A backup from before format 6 has no Loans category: a custom one named like it becomes it, as
     * in an upgrade (it stays the user's). Without one, Loans is the app's own again.
     */
    private suspend fun replaceCategories(backup: List<BackupCategory>): CategoryMapping {
        val defaults = categoryDao.getAll().filter { it.isDefault || it.systemKey != null }
        val loansName = context.getString(DefaultCategories.loans.nameRes)
        val namedLoans = backup.takeIf { categories -> categories.none { it.systemKey == Category.LOANS_KEY } }
            ?.firstOrNull { !it.isDefault && it.systemKey == null && it.name.trim().equals(loansName, ignoreCase = true) }
        val legacy = backup.none { it.systemKey != null }
        val backupDefaults = HashMap<Long, BackupCategory>() // id here -> backup category
        val ids = HashMap<Long, Long>()
        for (category in backup) {
            val builtIn = if (category === namedLoans) {
                BuiltIn(defaults.first { it.systemKey == Category.LOANS_KEY }, styled = true)
            } else {
                builtInFor(category, defaults, legacy) ?: continue
            }
            ids[category.id] = builtIn.local.id
            if (builtIn.styled) backupDefaults.putIfAbsent(builtIn.local.id, category)
        }
        // Defaults may swap names (unique, case-insensitive): park them on temporary names first.
        defaults.forEach { categoryDao.update(it.copy(name = "$TEMP_NAME_PREFIX${it.id}")) }
        // The ones the backup doesn't have come last: the name they want may be one of the backup's.
        for (current in defaults.sortedBy { it.id !in backupDefaults }) {
            val fromBackup = backupDefaults[current.id]
            val isLoans = current.systemKey == Category.LOANS_KEY
            val target = when {
                fromBackup != null -> current.copy(
                    name = fromBackup.name,
                    iconKey = fromBackup.iconKey,
                    colorHex = fromBackup.colorHex,
                    isDefault = if (isLoans) fromBackup.isDefault else current.isDefault,
                    sortOrder = fromBackup.sortOrder,
                )
                isLoans -> DefaultCategories.loans.toEntity(loansName, current.sortOrder).copy(id = current.id)
                else -> current
            }
            categoryDao.update(target.copy(name = uniqueName(target.name, excludeId = current.id)))
        }
        var added = 0
        for (category in backup) {
            if (category.id in ids) continue
            ids[category.id] = categoryDao.insert(
                CategoryEntity(
                    name = uniqueName(category.name),
                    iconKey = category.iconKey,
                    colorHex = category.colorHex,
                    isDefault = false,
                    sortOrder = category.sortOrder,
                ),
            )
            added++
        }
        return CategoryMapping(ids, added)
    }

    /**
     * Merge: seeded categories map by their fixed id, Cards and Loans by their `systemKey`, others by
     * name (case-insensitive); a category that doesn't exist yet is added at the end. A Loans
     * category the user made comes in the place of the app's own, which nobody has seen yet.
     */
    private suspend fun mergeCategories(backup: List<BackupCategory>): CategoryMapping {
        val defaults = categoryDao.getAll().filter { it.isDefault || it.systemKey != null }
        val legacy = backup.none { it.systemKey != null }
        var sortOrder = categoryDao.maxSortOrder()
        val ids = HashMap<Long, Long>()
        var added = 0
        for (category in backup.sortedBy { it.sortOrder }) {
            val name = category.name.trim().ifEmpty { context.getString(R.string.backup_unnamed_category) }
            val existing = builtInFor(category, defaults, legacy)?.local ?: categoryDao.getByName(name)
            if (existing != null) {
                ids[category.id] = existing.id
                if (existing.systemKey == Category.LOANS_KEY && existing.isDefault && !category.isDefault &&
                    !categoryDao.hasDocuments(existing.id)
                ) {
                    categoryDao.update(
                        existing.copy(
                            name = uniqueName(name, excludeId = existing.id),
                            iconKey = category.iconKey,
                            colorHex = category.colorHex,
                            isDefault = false,
                            sortOrder = ++sortOrder,
                        ),
                    )
                    added++
                }
                continue
            }
            ids[category.id] = categoryDao.insert(
                CategoryEntity(
                    name = name,
                    iconKey = category.iconKey,
                    colorHex = category.colorHex,
                    isDefault = false,
                    sortOrder = ++sortOrder,
                ),
            )
            added++
        }
        return CategoryMapping(ids, added)
    }

    /** Replace: the backup's family members as they are (the current ones were deleted). Backup id → new id. */
    private suspend fun replacePeople(backup: List<BackupPerson>): Map<Long, Long> {
        val ids = HashMap<Long, Long>()
        for (person in backup.sortedBy { it.sortOrder }) {
            if (person.id in ids) continue
            val name = person.name.trim()
            if (name.isEmpty()) continue
            // Names are unique (NOCASE): a hand-edited backup with two "Riya"s maps both to one.
            val existing = personDao.getByName(name)
            ids[person.id] = existing?.id ?: personDao.insert(
                PersonEntity(
                    name = name,
                    colorHex = person.colorHex,
                    sortOrder = person.sortOrder,
                    createdAt = parseOrDamaged { Instant.parse(person.createdAt) },
                ),
            )
        }
        return ids
    }

    /**
     * Merge: family members are matched by name (case-insensitive); a matched person keeps this
     * phone's color. Names not found are added at the end. Backup id → id here.
     */
    private suspend fun mergePeople(backup: List<BackupPerson>): Map<Long, Long> {
        var sortOrder = personDao.maxSortOrder()
        val ids = HashMap<Long, Long>()
        for (person in backup.sortedBy { it.sortOrder }) {
            if (person.id in ids) continue
            val name = person.name.trim()
            if (name.isEmpty()) continue
            val existing = personDao.getByName(name)
            ids[person.id] = existing?.id ?: personDao.insert(
                PersonEntity(
                    name = name,
                    colorHex = person.colorHex,
                    sortOrder = ++sortOrder,
                    createdAt = parseOrDamaged { Instant.parse(person.createdAt) },
                ),
            )
        }
        return ids
    }

    /**
     * Money (section 17), after documents and people so links can be mapped. [restored] (backup id
     * -> new id) are the documents this restore added, [duplicates] those that were already here in
     * a merge (backup id -> id here).
     * - Replace: the backup's categories and labels as they are; a backup from before format 4 has
     *   none, so the seeds are put back instead. System categories ("emi", "insurance") always exist after.
     * - Merge: categories are matched by system key, then kind + name; labels by name (a card's
     *   label also by its card). Anything not found is added at the end.
     * - Bills and subscriptions: see [restoreCommitments]; loans: see [restoreLoans].
     * Transactions are added with mapped ids. In a merge one is left out when the same date, kind,
     * amount, category and note is already here (before the restore), or the same entry edited since:
     * it keeps its creation time, and the phone's version stays (D160). One that pays a due already
     * paid here is left out too (D167): both phones recorded the same auto-debit. An EMI likewise.
     */
    private suspend fun restoreMoney(
        data: BackupData,
        mode: RestoreMode,
        people: Map<Long, Long>,
        restored: Map<Long, Long>,
        duplicates: Map<Long, Long>,
    ): RestoredMoney {
        val replace = mode == RestoreMode.REPLACE
        val documents = duplicates + restored
        // What was here before the restore, by what makes a backup's transaction the same one -> its id.
        val existingTransactions = HashMap<TransactionKey, Long>()
        val existingCreatedAt = HashMap<Instant, Long>()
        val existingPaidDues = HashSet<PaidDue>()
        if (!replace) {
            val loans = loanDao.getAll().mapTo(HashSet()) { it.documentId }
            val names = moneyCategoryDao.getAll().associate { it.id to it.name }
            for (entity in moneyTransactionDao.getAll()) {
                existingTransactions.putIfAbsent(TransactionKey.of(entity, names[entity.categoryId]), entity.id)
                existingCreatedAt.putIfAbsent(entity.createdAt, entity.id)
                entity.paidDue(loans)?.let { existingPaidDues += it }
            }
        }

        // Categories
        if (replace && data.moneyCategories.isEmpty()) MoneyDefaults.categoryEntities(context).forEach { moneyCategoryDao.insert(it) }
        val categoryIds = HashMap<Long, Long>() // backup id -> id here
        val kinds = HashMap<Long, MoneyKind>() // id here -> kind
        val nextSort = HashMap<MoneyKind, Int>()
        for (category in data.moneyCategories.sortedBy { it.sortOrder }) {
            if (category.id in categoryIds) continue
            val kind = category.kindOrNull() ?: continue
            val name = category.name.trim().ifEmpty { context.getString(R.string.money_unnamed) }
            val local = category.systemKey?.let { moneyCategoryDao.getBySystemKey(it) }?.takeIf { it.kind == kind }
                ?: moneyCategoryDao.getByName(kind, name)
            val id = local?.id ?: moneyCategoryDao.insert(
                MoneyCategoryEntity(
                    kind = kind,
                    name = name,
                    iconKey = category.iconKey,
                    colorHex = category.colorHex,
                    sortOrder = if (replace) {
                        category.sortOrder
                    } else {
                        (nextSort[kind] ?: (moneyCategoryDao.maxSortOrder(kind) + 1)).also { nextSort[kind] = it + 1 }
                    },
                    // In a merge the seeded ones are here already; "card_bill" comes with the first card that uses it.
                    systemKey = category.systemKey?.takeIf { moneyCategoryDao.getBySystemKey(it) == null },
                ),
            )
            categoryIds[category.id] = id
            kinds[id] = kind
        }
        if (replace) ensureSystemMoneyCategories()
        val budgetsAdded = restoreBudgets(data.budgets, categoryIds.filterValues { kinds[it] == MoneyKind.EXPENSE })

        // Paid with
        if (replace && data.moneyAccounts.isEmpty()) moneyAccountDao.insert(MoneyDefaults.cashAccount(context))
        val accountIds = HashMap<Long, Long>()
        var accountSort = moneyAccountDao.maxSortOrder()
        for (account in data.moneyAccounts.sortedBy { it.sortOrder }) {
            if (account.id in accountIds) continue
            val type = account.typeOrDefault()
            val cardId = account.cardDocumentId?.let(documents::get)?.takeIf { type == AccountType.CARD }
            val name = account.name.trim().ifEmpty { context.getString(R.string.money_unnamed) }
            val local = moneyAccountDao.getByName(name) ?: cardId?.let { moneyAccountDao.getByCard(it) }
            accountIds[account.id] = local?.id ?: moneyAccountDao.insert(
                MoneyAccountEntity(
                    name = name,
                    type = type,
                    cardDocumentId = cardId,
                    sortOrder = if (replace) account.sortOrder else ++accountSort,
                    isArchived = account.isArchived,
                    createdAt = parseOrDamaged { Instant.parse(account.createdAt) },
                ),
            )
            // The card was deleted here and came back with the backup: its label gets it again.
            if (local?.type == AccountType.CARD && local.cardDocumentId == null && cardId != null &&
                moneyAccountDao.getByCard(cardId) == null
            ) {
                moneyAccountDao.relinkCard(local.id, cardId)
            }
        }

        val commitments = restoreCommitments(
            backup = data.commitments,
            replace = replace,
            categories = categoryIds.filterValues { kinds[it] == MoneyKind.EXPENSE },
            accounts = accountIds,
            people = people,
            documents = documents,
        )
        val loansAdded = restoreLoans(data.loans, accountIds, restored, duplicates)

        // Transactions
        val loans = loanDao.getAll().mapTo(HashSet()) { it.documentId }
        val cards = cardDao.getAll().mapTo(HashSet()) { it.documentId }
        val loansAndCardsBack = restored.values.filterTo(HashSet()) { it in loans || it in cards }
        val categoryNames = moneyCategoryDao.getAll().associate { it.id to it.name }
        var added = 0
        for (transaction in data.moneyTransactions) {
            val kind = TransactionKind.entries.firstOrNull { it.name == transaction.kind } ?: continue
            val entity = parseOrDamaged {
                transaction.toEntityOrNull(
                    categoryId = transaction.categoryId?.let(categoryIds::get)?.takeIf { kinds[it] == kind.categoryKind },
                    accountId = transaction.accountId?.let(accountIds::get),
                    toAccountId = transaction.toAccountId?.let(accountIds::get),
                    personId = transaction.personId?.let(people::get),
                    documentId = transaction.documentId?.let(documents::get),
                    commitmentId = transaction.commitmentId?.let(commitments.ids::get),
                )
            } ?: continue
            val here = existingCreatedAt[entity.createdAt]
                ?: existingTransactions[TransactionKey.of(entity, categoryNames[entity.categoryId])]
            if (here != null) {
                // The bill was deleted here and came back with the backup: its payments get it again.
                if (entity.commitmentId != null && entity.dueDate != null) {
                    moneyTransactionDao.relinkCommitment(here, entity.commitmentId, entity.dueDate)
                }
                // Likewise a loan or a card that came back.
                if (entity.documentId != null && entity.documentId in loansAndCardsBack) {
                    moneyTransactionDao.relinkDocument(here, entity.documentId)
                }
                continue
            }
            if (entity.paidDue(loans) in existingPaidDues) continue
            moneyTransactionDao.insert(entity)
            added++
        }
        return RestoredMoney(
            transactions = added,
            commitments = commitments.added,
            loans = loansAdded,
            budgets = budgetsAdded,
            debts = restoreDebts(data.debts, replace),
        )
    }

    private class RestoredMoney(val transactions: Int, val commitments: Int, val loans: Int, val budgets: Int, val debts: Int)

    /**
     * Money lent and borrowed (format 9). Replace: as they are. Merge (D238): one is already here
     * when it has the same creation time, or else the same direction, name (any case), date and
     * amount; the phone's version stays, and each one here stands for one of the backup's at most.
     * Returns how many were added.
     */
    private suspend fun restoreDebts(backup: List<BackupDebt>, replace: Boolean): Int {
        val existing = if (replace) emptyList() else debtDao.getAll()
        val byCreatedAt = existing.associateByTo(HashMap()) { it.createdAt }
        val byKey = existing.groupByTo(HashMap()) { DebtKey.of(it) }
        val matched = HashSet<Long>()
        var added = 0
        for (debt in backup) {
            val entity = parseOrDamaged { debt.toEntityOrNull() } ?: continue
            val here = byCreatedAt[entity.createdAt]?.takeIf { it.id !in matched }
                ?: byKey[DebtKey.of(entity)]?.firstOrNull { it.id !in matched }
            if (here != null) {
                matched += here.id
                continue
            }
            debtDao.upsert(entity)
            added++
        }
        return added
    }

    private data class DebtKey(val direction: DebtDirection, val name: String, val date: LocalDate, val amountMinor: Long) {
        companion object {
            fun of(entity: DebtEntity) = DebtKey(entity.direction, entity.name.lowercase(Locale.ROOT), entity.date, entity.amountMinor)
        }
    }

    /**
     * Budgets (format 8) follow their expense category ([categories]: backup id → id here). A
     * category that has a budget here keeps it (merge, D232). Returns how many were added.
     */
    private suspend fun restoreBudgets(backup: List<BackupBudget>, categories: Map<Long, Long>): Int {
        var added = 0
        for (budget in backup) {
            val categoryId = categories[budget.categoryId] ?: continue
            if (budgetDao.getByCategory(categoryId) != null) continue
            val entity = parseOrDamaged { budget.toEntityOrNull(categoryId) } ?: continue
            budgetDao.upsert(entity)
            added++
        }
        return added
    }

    private class CommitmentMapping(val ids: Map<Long, Long>, val added: Int)

    /**
     * Bills and subscriptions (format 5). Replace: as they are. Merge (D167): the same one is
     * already here when it has the same creation time, or else the same title (any case), frequency
     * and person; the phone's version stays, and each one here stands for one of the backup's at
     * most. Skipped dues are added to it. Anything not found is added. Backup id → id here.
     */
    private suspend fun restoreCommitments(
        backup: List<BackupCommitment>,
        replace: Boolean,
        categories: Map<Long, Long>,
        accounts: Map<Long, Long>,
        people: Map<Long, Long>,
        documents: Map<Long, Long>,
    ): CommitmentMapping {
        val entities = LinkedHashMap<Long, CommitmentEntity>() // backup id -> row
        for (commitment in backup) {
            if (commitment.id in entities) continue
            entities[commitment.id] = parseOrDamaged {
                commitment.toEntityOrNull(
                    title = commitment.title.trim().ifEmpty { context.getString(R.string.money_unnamed) },
                    categoryId = commitment.categoryId?.let(categories::get),
                    accountId = commitment.accountId?.let(accounts::get),
                    personId = commitment.personId?.let(people::get),
                    documentId = commitment.documentId?.let(documents::get),
                )
            } ?: continue
        }

        val ids = HashMap<Long, Long>()
        val here = if (replace) mutableListOf() else commitmentDao.getAll().toMutableList()
        fun match(isSame: (CommitmentEntity, CommitmentEntity) -> Boolean) {
            for ((backupId, entity) in entities) {
                if (backupId in ids) continue
                val same = here.firstOrNull { isSame(it, entity) } ?: continue
                ids[backupId] = same.id
                here -= same
            }
        }
        match { a, b -> a.createdAt == b.createdAt }
        match { a, b -> CommitmentKey.of(a) == CommitmentKey.of(b) }

        var added = 0
        for ((backupId, entity) in entities) {
            if (backupId in ids) continue
            ids[backupId] = commitmentDao.insert(entity)
            added++
        }
        for (commitment in backup) {
            val id = ids[commitment.id] ?: continue
            commitmentDao.insertSkips(commitment.skippedDues.map { CommitmentSkipEntity(id, parseOrDamaged { LocalDate.parse(it) }) })
        }
        return CommitmentMapping(ids, added)
    }

    /** The same bill (merge): title (any case), frequency and person ("School fees" of two children are two). */
    private data class CommitmentKey(val title: String, val frequency: CommitmentFrequency, val personId: Long?) {
        companion object {
            fun of(entity: CommitmentEntity) = CommitmentKey(entity.title.trim().lowercase(), entity.frequency, entity.personId)
        }
    }

    /**
     * Loans (format 6) follow their document: with a document this restore added, the loan is added
     * too. When the document was already here its loan stays as it is, and only prepayments and rate
     * changes it doesn't have are added, as their payments are; a document here without loan details
     * gets them. An event is the same one when it has the same creation time, or else the same date,
     * kind, amount and rate; each one here stands for one of the backup's at most. Returns how many
     * loans were added.
     */
    private suspend fun restoreLoans(
        backup: List<BackupLoan>,
        accounts: Map<Long, Long>,
        restored: Map<Long, Long>,
        duplicates: Map<Long, Long>,
    ): Int {
        var added = 0
        for (loan in backup) {
            val documentId = restored[loan.documentId] ?: duplicates[loan.documentId] ?: continue
            if (loanDao.getByDocument(documentId) == null) {
                val entity = parseOrDamaged { loan.toEntityOrNull(documentId, loan.accountId?.let(accounts::get)) } ?: continue
                loanDao.upsert(entity)
                added++
            }
            val here = loanDao.getEvents(documentId).toMutableList()
            var events = loan.events.mapNotNull { event -> parseOrDamaged { event.toEntityOrNull(documentId) } }
            fun leaveOut(isSame: (LoanEventEntity, LoanEventEntity) -> Boolean) {
                events = events.filterNot { event -> here.firstOrNull { isSame(it, event) }?.let(here::remove) ?: false }
            }
            leaveOut { a, b -> a.createdAt == b.createdAt }
            leaveOut { a, b -> LoanEventKey.of(a) == LoanEventKey.of(b) }
            events.forEach { loanDao.insertEvent(it) }
        }
        return added
    }

    /**
     * Card bills (format 7) follow their card. When the card was already here, what this phone knows
     * stays, and only statements of months it doesn't have are added. Returns how many were added.
     */
    private suspend fun restoreCardBills(backup: List<BackupCard>, restored: Map<Long, Long>, duplicates: Map<Long, Long>): Int {
        var added = 0
        for (card in backup) {
            val documentId = restored[card.documentId] ?: duplicates[card.documentId] ?: continue
            if (cardDao.getByDocument(documentId) == null) continue
            parseOrDamaged { card.toBillingOrNull(documentId) }?.let { cardBillDao.insertBilling(it) }
            val months = cardBillDao.getStatements(documentId).mapTo(HashSet()) { YearMonth.from(it.statementDate) }
            for (statement in card.statements) {
                val entity = parseOrDamaged { statement.toEntityOrNull(documentId) } ?: continue
                if (!months.add(YearMonth.from(entity.statementDate))) continue
                cardBillDao.upsertStatement(entity)
                added++
            }
        }
        return added
    }

    /** The same prepayment or rate change of one loan (merge). */
    private data class LoanEventKey(val date: LocalDate, val kind: LoanEventKind, val amountMinor: Long?, val newRateBps: Int?) {
        companion object {
            fun of(entity: LoanEventEntity) = LoanEventKey(entity.date, entity.kind, entity.amountMinor, entity.newRateBps)
        }
    }

    /** A due of a bill or a loan (by its document). Both have at most one in a month (D162). */
    private data class PaidDue(val commitmentId: Long?, val loanId: Long?, val month: YearMonth)

    /** The due it pays, or null. An EMI is an entry of one of the [loans] with a due and a principal. */
    private fun MoneyTransactionEntity.paidDue(loans: Set<Long>): PaidDue? = when {
        dueDate == null -> null
        commitmentId != null -> PaidDue(commitmentId, null, YearMonth.from(dueDate))
        documentId != null && principalMinor != null && documentId in loans -> PaidDue(null, documentId, YearMonth.from(dueDate))
        else -> null
    }

    /** Puts back a system money category a backup didn't have: adopts one with its name, or adds it. */
    private suspend fun ensureSystemMoneyCategories() {
        for (seed in MoneyDefaults.categories) {
            val key = seed.systemKey ?: continue
            if (moneyCategoryDao.getBySystemKey(key) != null) continue
            val name = context.getString(seed.nameRes)
            val adopted = moneyCategoryDao.getByName(seed.kind, name)
            if (adopted != null) {
                moneyCategoryDao.update(adopted.copy(systemKey = key))
            } else {
                moneyCategoryDao.insert(
                    MoneyCategoryEntity(
                        kind = seed.kind,
                        name = name,
                        iconKey = seed.iconKey,
                        colorHex = seed.colorHex,
                        sortOrder = moneyCategoryDao.maxSortOrder(seed.kind) + 1,
                        systemKey = key,
                    ),
                )
            }
        }
    }

    /** The same money record (merge): date, kind, amount, category name (any case) and note. */
    private data class TransactionKey(
        val date: LocalDate,
        val kind: TransactionKind,
        val amountMinor: Long,
        val category: String,
        val note: String,
    ) {
        companion object {
            fun of(entity: MoneyTransactionEntity, categoryName: String?) = TransactionKey(
                date = entity.date,
                kind = entity.kind,
                amountMinor = entity.amountMinor,
                category = categoryName.orEmpty().trim().lowercase(),
                note = entity.note.orEmpty().trim(),
            )
        }
    }

    /** [name], or "name (2)", "name (3)" ... if another category already uses it. */
    private suspend fun uniqueName(name: String, excludeId: Long = 0): String {
        val base = name.trim().ifEmpty { context.getString(R.string.backup_unnamed_category) }
        if (!categoryDao.isNameTaken(base, excludeId)) return base
        var n = 2
        while (categoryDao.isNameTaken("$base ($n)", excludeId)) n++
        return "$base ($n)"
    }

    /**
     * Brings a restored reminder up to date:
     * - EXPIRY: trigger date recomputed from the document's expiry date and the offset
     *   (dropped if the document no longer has an expiry date);
     * - repeating CUSTOM reminders whose date has passed move to their next date (today or later).
     * `lastFiredAt` is kept, so nothing fires twice.
     */
    private fun ReminderEntity.recomputed(expiryDate: LocalDate?, today: LocalDate): ReminderEntity? = when (type) {
        ReminderType.EXPIRY -> {
            val offset = offsetDays
            if (expiryDate == null || offset == null) null else copy(triggerDate = expiryDate.minusDays(offset.toLong()))
        }
        // Section 13: restored with its card instead (restoreBillReminder).
        ReminderType.CARD_BILL -> null
        ReminderType.CUSTOM ->
            if (repeat == ReminderRepeat.NONE || triggerDate >= today) {
                this
            } else {
                copy(triggerDate = toDomain().nextTriggerAfter(today.minusDays(1)) ?: triggerDate)
            }
    }

    private inline fun <T> parseOrDamaged(block: () -> T): T = try {
        block()
    } catch (e: DateTimeParseException) {
        throw BackupException(BackupError.DAMAGED, e)
    } catch (e: IllegalArgumentException) {
        throw BackupException(BackupError.DAMAGED, e)
    }

    private companion object {
        const val TAG = "BackupImporter"
        const val BUFFER_SIZE = 64 * 1024
        /** Head room kept free on the phone besides the restored files. */
        const val SPACE_MARGIN_BYTES = 20L * 1024 * 1024
        /** A file may be a little larger than its recorded size (e.g. edited metadata); not much. */
        const val SIZE_SLACK_BYTES = 1024L * 1024
        const val TEMP_NAME_PREFIX = "\u0001restore-"
    }
}
