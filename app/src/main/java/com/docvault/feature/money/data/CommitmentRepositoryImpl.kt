package com.docvault.feature.money.data

import androidx.room.withTransaction
import com.docvault.core.database.AppDatabase
import com.docvault.core.util.Money
import com.docvault.feature.cards.domain.CardBillDates
import com.docvault.feature.documents.data.DocumentDao
import com.docvault.feature.money.domain.Commitment
import com.docvault.feature.money.domain.CommitmentRepository
import com.docvault.feature.money.domain.MoneyDue
import com.docvault.feature.money.domain.MoneyDues
import com.docvault.feature.money.domain.MoneyKind
import com.docvault.feature.money.domain.MoneyTransaction
import com.docvault.feature.money.domain.TransactionKind
import com.docvault.feature.people.data.PersonDao
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class CommitmentRepositoryImpl @Inject constructor(
    private val database: AppDatabase,
    private val commitmentDao: CommitmentDao,
    private val transactionDao: MoneyTransactionDao,
    private val categoryDao: MoneyCategoryDao,
    private val accountDao: MoneyAccountDao,
    private val personDao: PersonDao,
    private val documentDao: DocumentDao,
) : CommitmentRepository {

    override fun observeCommitments(): Flow<List<Commitment>> =
        commitmentDao.observeAll().map { rows -> rows.map { it.toDomain() } }

    override suspend fun getCommitment(id: Long): Commitment? = commitmentDao.getById(id)?.toDomain()

    override suspend fun saveCommitment(commitment: Commitment, today: LocalDate): Long = database.withTransaction {
        val clean = checked(commitment)
        if (clean.id == 0L) {
            return@withTransaction commitmentDao.insert(
                clean.copy(autoRecordedThrough = null, remindedOn = null, createdAt = Instant.now()).toEntity(),
            )
        }
        val stored = requireNotNull(commitmentDao.getById(clean.id)) { "Commitment ${clean.id} no longer exists" }.toDomain()
        val startsRecording = clean.recordsItself && !stored.recordsItself
        commitmentDao.update(
            clean.copy(
                isActive = stored.isActive,
                autoRecordedThrough = if (startsRecording) today.minusDays(1) else stored.autoRecordedThrough,
                remindedOn = stored.remindedOn,
                createdAt = stored.createdAt,
            ).toEntity(),
        )
        stored.id
    }

    override suspend fun setActive(id: Long, active: Boolean, today: LocalDate) {
        database.withTransaction {
            val stored = commitmentDao.getById(id) ?: return@withTransaction
            if (stored.isActive == active) return@withTransaction
            commitmentDao.setActive(id, active)
            if (active) {
                // A skip next to a payment changes nothing: the payment counts.
                val passed = MoneyDues.datesIn(stored.toDomain(), stored.anchorDate, today.minusDays(1))
                commitmentDao.insertSkips((passed - settledDates(id, passed)).map { CommitmentSkipEntity(id, it) })
            }
        }
    }

    override suspend fun deleteCommitment(id: Long) {
        database.withTransaction {
            transactionDao.clearDueDates(id)
            commitmentDao.deleteById(id)
        }
    }

    override fun observeDues(from: LocalDate, to: LocalDate, today: LocalDate): Flow<List<MoneyDue>> =
        combine(commitmentDao.observeAll(), transactionDao.observeDuePayments(), commitmentDao.observeSkips()) { rows, payments, skips ->
            MoneyDues.duesIn(rows.map { it.toDomain() }, payments.map { it.toDomain() }, skips.map { it.toDomain() }, from, to, today)
        }

    override suspend fun getDuesUntil(to: LocalDate, today: LocalDate): List<MoneyDue> = database.withTransaction {
        val commitments = commitmentDao.getAllRows().map { it.toDomain() }
        val from = commitments.minOfOrNull { it.anchorDate } ?: return@withTransaction emptyList()
        MoneyDues.duesIn(
            commitments = commitments,
            payments = transactionDao.getDuePayments().map { it.toDomain() },
            skipped = commitmentDao.getAllSkips().map { it.toDomain() },
            from = from,
            to = to,
            today = today,
        )
    }

    override suspend fun lastPayment(commitmentId: Long): MoneyTransaction? =
        transactionDao.lastDuePayment(commitmentId)?.toDomain()

    override suspend fun skipDue(commitmentId: Long, dueDate: LocalDate) =
        commitmentDao.insertSkips(listOf(CommitmentSkipEntity(commitmentId, dueDate)))

    override suspend fun unskipDue(commitmentId: Long, dueDate: LocalDate) = commitmentDao.deleteSkip(commitmentId, dueDate)

    override suspend fun recordAutoDebits(today: LocalDate, now: Instant): Int = database.withTransaction {
        var recorded = 0
        for (entity in commitmentDao.getAll()) {
            val commitment = entity.toDomain()
            val amount = commitment.amountMinor
            if (!commitment.isActive || !commitment.recordsItself || amount == null) continue
            val from = commitment.autoRecordedThrough?.plusDays(1) ?: commitment.anchorDate
            val dates = MoneyDues.datesIn(commitment, from, today)
            if (dates.isEmpty()) continue
            for (date in dates - settledDates(commitment.id, dates)) {
                // A merge takes two entries with the same creation time for one (D160): keep them apart.
                val createdAt = now.plusMillis(recorded.toLong())
                transactionDao.insert(
                    MoneyTransactionEntity(
                        kind = TransactionKind.EXPENSE,
                        amountMinor = amount,
                        currencyCode = commitment.currencyCode,
                        date = date,
                        categoryId = commitment.categoryId,
                        accountId = commitment.accountId,
                        toAccountId = null,
                        personId = commitment.personId,
                        documentId = commitment.documentId,
                        note = commitment.title,
                        createdAt = createdAt,
                        updatedAt = createdAt,
                        commitmentId = commitment.id,
                        dueDate = date,
                    ),
                )
                recorded++
            }
            commitmentDao.setAutoRecordedThrough(commitment.id, dates.last())
        }
        recorded
    }

    override suspend fun markReminded(ids: Collection<Long>, day: LocalDate) = commitmentDao.setRemindedOn(ids, day)

    /** Those of [dates] whose month already has a payment or a skip ([MoneyDues]). */
    private suspend fun settledDates(commitmentId: Long, dates: List<LocalDate>): Set<LocalDate> {
        val paid = transactionDao.getDuePayments().filter { it.commitmentId == commitmentId }.mapNotNull { it.dueDate }
        val skipped = commitmentDao.getAllSkips().filter { it.commitmentId == commitmentId }.map { it.dueDate }
        val months = (paid + skipped).mapTo(HashSet(), YearMonth::from)
        return dates.filterTo(HashSet()) { YearMonth.from(it) in months }
    }

    /** Validates [commitment], puts its anchor on the due day and drops links to rows gone since. */
    private suspend fun checked(commitment: Commitment): Commitment {
        val title = commitment.title.trim()
        require(title.isNotEmpty()) { "Title must not be blank" }
        val amount = commitment.amountMinor
        require(amount == null || amount > 0) { "Amount must be more than 0" }
        require(amount != null || commitment.isVariable) { "Only a varying bill can have no amount" }
        val currency = requireNotNull(Money.currencyOrNull(commitment.currencyCode)) { "Unknown currency ${commitment.currencyCode}" }
        require(commitment.dueDay in 1..LAST_DUE_DAY) { "Due day ${commitment.dueDay} is not in 1..$LAST_DUE_DAY" }
        val anchor = CardBillDates.dueIn(YearMonth.from(commitment.anchorDate), commitment.dueDay)
        require(commitment.endDate == null || commitment.endDate >= anchor) { "The end is before the first due" }
        commitment.categoryId?.let { id ->
            val category = requireNotNull(categoryDao.getById(id)) { "Category $id no longer exists" }
            require(category.kind == MoneyKind.EXPENSE) { "Category $id is for ${category.kind}" }
        }
        return commitment.copy(
            title = title,
            currencyCode = currency.currencyCode,
            anchorDate = anchor,
            accountId = commitment.accountId?.takeIf { accountDao.getById(it) != null },
            personId = commitment.personId?.takeIf { personDao.getById(it) != null },
            documentId = commitment.documentId?.takeIf { documentDao.getById(it) != null },
            remindDaysBefore = commitment.remindDaysBefore?.coerceIn(0, Commitment.MAX_REMIND_DAYS_BEFORE),
        )
    }

    private companion object {
        const val LAST_DUE_DAY = 31
    }
}
