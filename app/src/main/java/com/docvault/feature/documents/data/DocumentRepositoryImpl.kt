package com.docvault.feature.documents.data

import android.net.Uri
import android.util.Log
import androidx.room.withTransaction
import com.docvault.core.database.AppDatabase
import com.docvault.core.files.FileImportException
import com.docvault.core.files.FileStore
import com.docvault.feature.documents.work.TextIndexScheduler
import com.docvault.core.files.PdfPageRenderer
import com.docvault.core.files.PendingFile
import com.docvault.feature.cards.data.CardDao
import com.docvault.feature.cards.data.CardDetailsEntity
import com.docvault.feature.categories.data.CategoryDao
import com.docvault.feature.categories.domain.Category
import com.docvault.feature.documents.domain.Attachment
import com.docvault.feature.documents.domain.DeleteResult
import com.docvault.feature.documents.domain.AttachmentImportResult
import com.docvault.feature.documents.domain.Document
import com.docvault.feature.documents.domain.DocumentDetails
import com.docvault.feature.documents.domain.DocumentRepository
import com.docvault.feature.money.data.CardBillDao
import com.docvault.feature.money.data.CardBillingEntity
import com.docvault.feature.money.data.CardStatementEntity
import com.docvault.feature.money.data.CommitmentDao
import com.docvault.feature.money.data.LoanDao
import com.docvault.feature.money.data.LoanDetailsEntity
import com.docvault.feature.money.data.LoanEventEntity
import com.docvault.feature.money.data.MoneyAccountDao
import com.docvault.feature.money.data.MoneyTransactionDao
import com.docvault.feature.people.data.PersonDao
import com.docvault.feature.people.data.toDomain
import com.docvault.feature.people.domain.PersonNames
import com.docvault.feature.reminders.data.ReminderDao
import com.docvault.feature.reminders.data.ReminderEntity
import com.docvault.feature.reminders.data.ReminderScheduler
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import java.io.IOException
import java.time.Instant
import java.util.concurrent.ConcurrentHashMap
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

@OptIn(ExperimentalCoroutinesApi::class)
@Singleton
class DocumentRepositoryImpl @Inject constructor(
    private val database: AppDatabase,
    private val documentDao: DocumentDao,
    private val attachmentDao: AttachmentDao,
    private val fileStore: FileStore,
    private val reminderScheduler: ReminderScheduler,
    private val reminderDao: ReminderDao,
    private val categoryDao: CategoryDao,
    private val textIndexScheduler: TextIndexScheduler,
    private val personDao: PersonDao,
    private val cardDao: CardDao,
    private val moneyAccountDao: MoneyAccountDao,
    private val moneyTransactionDao: MoneyTransactionDao,
    private val commitmentDao: CommitmentDao,
    private val loanDao: LoanDao,
    private val cardBillDao: CardBillDao,
) : DocumentRepository {

    /** Rows of documents deleted with Undo still possible, by document id (process memory only). */
    private val recentlyDeleted = ConcurrentHashMap<Long, DeletedDocument>()

    private class DeletedDocument(
        val document: DocumentEntity,
        val attachments: List<AttachmentEntity>,
        val reminders: List<ReminderEntity>,
        val card: CardDetailsEntity?,
        /** Section 17: what the delete unlinks (`ON DELETE SET NULL`). */
        val moneyLabelId: Long?,
        val transactionIds: List<Long>,
        val commitmentIds: List<Long>,
        val loan: LoanDetailsEntity?,
        val loanEvents: List<LoanEventEntity>,
        val cardBilling: CardBillingEntity?,
        val cardStatements: List<CardStatementEntity>,
    )

    override fun observeAll(): Flow<List<Document>> = documentDao.observeAll().mapToDomain()

    override fun observeByCategory(categoryId: Long): Flow<List<Document>> =
        documentDao.observeByCategory(categoryId).mapToDomain()

    override fun observeFavorites(): Flow<List<Document>> = documentDao.observeFavorites().mapToDomain()

    override fun observeRecent(limit: Int): Flow<List<Document>> =
        documentDao.observeRecent(limit).mapToDomain()

    override fun observeExpiringBetween(from: LocalDate, to: LocalDate): Flow<List<Document>> =
        documentDao.observeExpiringBetween(from, to).mapToDomain()

    override fun observeDetails(id: Long): Flow<DocumentDetails?> =
        documentDao.observeWithDetails(id).map { it?.toDomain() }

    /**
     * FTS over the documents and their files' text, plus family members' names (section 14): a
     * word that starts a person's name matches their documents, so "riya" finds all of Riya's and
     * "riya pass" finds her passport. The name isn't in the FTS index (it would go stale on rename).
     */
    override fun search(query: String): Flow<List<Document>> {
        val words = searchWords(query)
        if (words.isEmpty()) return flowOf(emptyList())
        val byText = withCardLast4(words, documentDao.search(toFtsQuery(words)))
        return personDao.observeAllWithCounts().flatMapLatest { rows ->
            val people = rows.map { it.person.toDomain() }
            val nameWords = words.associateWith { word -> PersonNames.startingWith(word, people).map { it.id } }
                .filterValues { it.isNotEmpty() }
            if (nameWords.isEmpty()) return@flatMapLatest byText.mapToDomain()
            val personIds = nameWords.values.flatten().toSet()
            val rest = words - nameWords.keys
            val candidates = if (rest.isEmpty()) documentDao.observeAll() else documentDao.search(toFtsQuery(rest))
            combine(byText, candidates) { found, others ->
                (found + others.filter { it.personId in personIds })
                    .distinctBy { it.id }
                    .sortedByDescending { it.updatedAt }
                    .map(DocumentEntity::toDomain)
            }
        }
    }

    /**
     * Section 13: a word of exactly 4 digits also finds the card ending in it ("4821", or "hdfc 4821"
     * when the other words match the card's document). Added to [found], newest first.
     */
    private fun withCardLast4(words: List<String>, found: Flow<List<DocumentEntity>>): Flow<List<DocumentEntity>> {
        val last4s = words.filter { word -> word.length == CARD_LAST4_LENGTH && word.all { it in '0'..'9' } }
        if (last4s.isEmpty()) return found
        val rest = words - last4s.toSet()
        val candidates = if (rest.isEmpty()) documentDao.observeAll() else documentDao.search(toFtsQuery(rest))
        return combine(found, candidates, cardDao.observeDocumentIdsByLast4(last4s)) { byText, others, cardIds ->
            val ids = cardIds.toSet()
            (byText + others.filter { it.id in ids })
                .distinctBy { it.id }
                .sortedByDescending { it.updatedAt }
        }
    }

    override fun searchFileText(query: String): Flow<Map<Long, String>> {
        val words = searchWords(query)
        if (words.isEmpty()) return flowOf(emptyMap())
        return documentDao.searchFileText(toFtsQuery(words)).map { matches ->
            // The first matching file of each document is enough for an excerpt.
            matches.filter { !it.text.isNullOrBlank() }
                .distinctBy { it.documentId }
                .associate { it.documentId to it.text.orEmpty() }
        }
    }

    override fun observeCount(): Flow<Int> = documentDao.observeCount()

    override suspend fun getById(id: Long): Document? = documentDao.getById(id)?.toDomain()

    override suspend fun save(document: Document): Long {
        val title = document.title.trim()
        require(title.isNotEmpty()) { "Document title must not be blank" }
        val now = Instant.now()
        val cleaned = document.copy(
            title = title,
            provider = document.provider.trimToNull(),
            referenceNumber = document.referenceNumber.trimToNull(),
            currency = document.currency.trimToNull()?.uppercase(),
            notes = document.notes.trimToNull(),
            updatedAt = now,
            // The person may have been deleted while the form was open (the foreign key would fail).
            personId = document.personId?.takeIf { personDao.getById(it) != null },
        )
        // The document and its automatic expiry reminders change together.
        return database.withTransaction {
            if (cleaned.id == 0L) {
                val id = documentDao.insert(cleaned.copy(createdAt = now).toEntity())
                if (cleaned.expiryDate != null) reminderScheduler.syncExpiryReminders(id, cleaned.expiryDate)
                id
            } else {
                val previous = documentDao.getById(cleaned.id)
                // Keep the original creation time even if the caller passed a stale/default one.
                val createdAt = previous?.createdAt ?: now
                documentDao.update(cleaned.copy(createdAt = createdAt).toEntity())
                // Only a new/changed/cleared date touches the reminders, so ones the user
                // deleted or switched off stay that way while the date stays the same.
                if (previous?.expiryDate != cleaned.expiryDate) {
                    reminderScheduler.syncExpiryReminders(cleaned.id, cleaned.expiryDate)
                }
                cleaned.id
            }
        }
    }

    override suspend fun setFavorite(id: Long, isFavorite: Boolean) {
        documentDao.setFavorite(id, isFavorite)
    }

    override suspend fun delete(id: Long) {
        // Attachment and reminder rows go with the document (ON DELETE CASCADE).
        documentDao.deleteById(id)
        // Then the files: filesDir/vault/<id>/ and the document's cached thumbnails.
        fileStore.deleteAllFor(id)
    }

    override suspend fun deleteWithUndo(id: Long): DeleteResult? {
        val snapshot = database.withTransaction {
            val document = documentDao.getById(id) ?: return@withTransaction null
            val copy = DeletedDocument(
                document,
                attachmentDao.getByDocument(id),
                reminderDao.getByDocument(id),
                cardDao.getByDocument(id),
                moneyAccountDao.getByCard(id)?.id,
                moneyTransactionDao.idsByDocument(id),
                commitmentDao.idsByDocument(id),
                loanDao.getByDocument(id),
                loanDao.getEvents(id),
                cardBillDao.getBilling(id),
                cardBillDao.getStatements(id),
            )
            documentDao.deleteById(id)
            copy
        } ?: return null
        recentlyDeleted[id] = snapshot
        val undoable = try {
            fileStore.moveToTrash(id)
            true
        } catch (e: IOException) {
            Log.w(TAG, "Could not keep files of document $id for undo", e)
            recentlyDeleted.remove(id)
            fileStore.deleteAllFor(id)
            false
        }
        return DeleteResult(documentId = id, title = snapshot.document.title, undoable = undoable)
    }

    override suspend fun undoDelete(id: Long): Boolean {
        val snapshot = recentlyDeleted.remove(id) ?: return false
        if (!fileStore.restoreFromTrash(id)) {
            fileStore.emptyTrash(id)
            return false
        }
        return try {
            database.withTransaction {
                // Same ids, so stored paths (vault/<id>/…) and notification ids stay valid.
                // The category may have been deleted meanwhile: then the document goes to Other.
                val categoryId = snapshot.document.categoryId
                    .takeIf { categoryDao.getById(it) != null } ?: Category.OTHER_ID
                // Likewise the family member: then no one is set.
                val personId = snapshot.document.personId?.takeIf { personDao.getById(it) != null }
                documentDao.insert(snapshot.document.copy(categoryId = categoryId, personId = personId))
                snapshot.attachments.forEach { attachmentDao.insert(it) }
                snapshot.reminders.forEach { reminderDao.insert(it) }
                // Section 13: the card details (sealed number included) come back as they were.
                snapshot.card?.let { cardDao.upsert(it) }
                snapshot.cardBilling?.let { cardBillDao.insertBilling(it) }
                snapshot.cardStatements.forEach { cardBillDao.upsertStatement(it) }
                // Section 17: so do the links from its "Paid with" label, money entries and bills.
                snapshot.moneyLabelId?.let { moneyAccountDao.relinkCard(it, id) }
                snapshot.transactionIds.forEach { moneyTransactionDao.relinkDocument(it, id) }
                snapshot.commitmentIds.forEach { commitmentDao.relinkDocument(it, id) }
                // And the loan, without its "Paid with" label if that was deleted meanwhile.
                snapshot.loan?.let { loan ->
                    loanDao.upsert(loan.copy(accountId = loan.accountId?.takeIf { moneyAccountDao.getById(it) != null }))
                    snapshot.loanEvents.forEach { loanDao.insertEvent(it) }
                }
            }
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Undo delete of document $id failed", e)
            fileStore.deleteAllFor(id)
            false
        }
    }

    override suspend fun finishDelete(id: Long) {
        recentlyDeleted.remove(id)
        fileStore.emptyTrash(id)
    }

    override fun observeAttachments(documentId: Long): Flow<List<Attachment>> =
        attachmentDao.observeByDocument(documentId).map { rows -> rows.map(AttachmentEntity::toDomain) }

    override fun observeCoverAttachments(): Flow<Map<Long, Attachment>> =
        attachmentDao.observeFirstPerDocument().map { rows ->
            rows.associate { it.documentId to it.toDomain() }
        }

    override suspend fun addAttachment(attachment: Attachment): Long {
        val createdAt = if (attachment.createdAt == Instant.EPOCH) Instant.now() else attachment.createdAt
        return attachmentDao.insert(attachment.copy(id = 0, createdAt = createdAt).toEntity())
    }

    override suspend fun deleteAttachment(attachment: Attachment) {
        attachmentDao.delete(attachment.toEntity())
        fileStore.delete(attachment)
    }

    override suspend fun getAttachment(id: Long): Attachment? = attachmentDao.getById(id)?.toDomain()

    override suspend fun importAttachments(documentId: Long, sources: List<Uri>): AttachmentImportResult =
        importEach(sources) { uri -> fileStore.importFromUri(documentId, uri) }

    override suspend fun attachPendingFiles(documentId: Long, files: List<PendingFile>): AttachmentImportResult =
        importEach(files) { pending -> fileStore.importPending(documentId, pending) }

    override suspend fun attachImagesAsPdf(
        documentId: Long,
        images: List<PendingFile>,
        displayName: String,
    ): AttachmentImportResult =
        importEach(listOf(images)) { fileStore.importImagesAsPdf(documentId, it, displayName) }

    override suspend fun shareableUri(attachment: Attachment): Uri = fileStore.shareableUri(attachment)

    override suspend fun openPdf(attachment: Attachment): PdfPageRenderer = fileStore.openPdf(attachment)

    /**
     * Stores each source with [store], then records the row. If the row cannot be inserted
     * (e.g. the document was deleted meanwhile) the copied file is removed again.
     */
    private suspend fun <T> importEach(
        sources: List<T>,
        store: suspend (T) -> Attachment,
    ): AttachmentImportResult {
        val saved = mutableListOf<Attachment>()
        val failures = mutableListOf<FileImportException>()
        for (source in sources) {
            val stored = try {
                store(source)
            } catch (e: FileImportException) {
                failures += e
                continue
            }
            try {
                val id = attachmentDao.insert(stored.toEntity())
                saved += stored.copy(id = id)
            } catch (e: CancellationException) {
                withContext(NonCancellable) { fileStore.delete(stored) }
                throw e
            } catch (e: Exception) {
                fileStore.delete(stored)
                failures += FileImportException.Unreadable(stored.displayName, e)
            }
        }
        // Section 12: read the new files' text for search in the background.
        if (saved.isNotEmpty()) textIndexScheduler.enqueue()
        return AttachmentImportResult(saved, failures)
    }

    private fun Flow<List<DocumentEntity>>.mapToDomain(): Flow<List<Document>> =
        map { rows -> rows.map(DocumentEntity::toDomain) }

    private fun String?.trimToNull(): String? = this?.trim()?.takeIf { it.isNotEmpty() }

    companion object {
        private const val TAG = "DocumentRepository"
        private const val CARD_LAST4_LENGTH = 4

        /**
         * Turns free text into a safe FTS4 MATCH expression: every word becomes a prefix term
         * and all terms must match (implicit AND). Punctuation (quotes, `-`, `*`, `:` ...) is
         * dropped so user input can never form FTS operators or a syntax error.
         * Returns null when nothing searchable remains.
         */
        internal fun toFtsQuery(input: String): String? = searchWords(input).takeIf { it.isNotEmpty() }?.let(::toFtsQuery)

        /** The searchable words of [input] (letters and digits; everything else separates words). */
        internal fun searchWords(input: String): List<String> = input
            .map { if (it.isLetterOrDigit()) it else ' ' }
            .joinToString("")
            .split(' ')
            .filter { it.isNotEmpty() }
            .distinct()

        private fun toFtsQuery(words: List<String>): String = words.joinToString(" ") { "$it*" }
    }
}
