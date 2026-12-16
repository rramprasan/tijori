package com.docvault.feature.money.data

import androidx.room.withTransaction
import com.docvault.core.database.AppDatabase
import com.docvault.core.util.Money
import com.docvault.feature.cards.domain.CardBillDates
import com.docvault.feature.money.domain.Commitment
import com.docvault.feature.money.domain.Loan
import com.docvault.feature.money.domain.LoanEvent
import com.docvault.feature.money.domain.LoanEventKind
import com.docvault.feature.money.domain.LoanRecord
import com.docvault.feature.money.domain.LoanRepository
import com.docvault.feature.money.domain.MoneyDue
import com.docvault.feature.money.domain.MoneyDues
import com.docvault.feature.money.domain.MoneyRepository
import com.docvault.feature.money.domain.MoneyTransaction
import com.docvault.feature.money.domain.TransactionKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class LoanRepositoryImpl @Inject constructor(
    private val database: AppDatabase,
    private val loanDao: LoanDao,
    private val accountDao: MoneyAccountDao,
    private val transactionDao: MoneyTransactionDao,
    private val moneyRepository: MoneyRepository,
) : LoanRepository {

    override fun observeLoans(): Flow<List<LoanRecord>> =
        combine(loanDao.observeAllRows(), loanDao.observeAllEvents(), ::records).flowOn(Dispatchers.Default)

    override fun observeLoan(documentId: Long): Flow<LoanRecord?> =
        observeLoans().map { loans -> loans.firstOrNull { it.loan.documentId == documentId } }.distinctUntilChanged()

    override suspend fun getLoan(documentId: Long): LoanRecord? = allRecords().firstOrNull { it.loan.documentId == documentId }

    private suspend fun allRecords(): List<LoanRecord> = database.withTransaction { records(loanDao.getAllRows(), loanDao.getAllEvents()) }

    private fun records(loans: List<LoanRow>, events: List<LoanEventEntity>): List<LoanRecord> {
        val byLoan = events.groupBy({ it.loanDocumentId }, { it.toDomain() })
        return loans.map { it.toDomain(byLoan[it.loan.documentId].orEmpty()) }
    }

    override suspend fun saveLoan(loan: Loan, today: LocalDate) {
        database.withTransaction {
            val clean = checked(loan)
            val stored = loanDao.getByDocument(clean.documentId)
            val startsRecording = stored != null && clean.autoDebit && !stored.autoDebit
            loanDao.upsert(
                clean.copy(
                    autoRecordedThrough = if (startsRecording) today.minusDays(1) else stored?.autoRecordedThrough,
                    remindedOn = stored?.remindedOn,
                ).toEntity(),
            )
        }
    }

    override suspend fun deleteLoan(documentId: Long) = loanDao.deleteByDocument(documentId)

    override suspend fun addEvent(event: LoanEvent): Long {
        require(event.newEmiMinor == null || event.newEmiMinor > 0) { "The EMI must be more than 0" }
        // Each kind keeps only its own field.
        val clean = when (event.kind) {
            LoanEventKind.PREPAYMENT -> {
                require((event.amountMinor ?: 0) > 0) { "A prepayment needs an amount" }
                event.copy(newRateBps = null)
            }
            LoanEventKind.RATE_CHANGE -> {
                require(event.newRateBps in 0..Loan.MAX_RATE_BPS) { "A rate change needs a rate" }
                event.copy(amountMinor = null)
            }
        }
        return loanDao.insertEvent(clean.copy(id = 0, createdAt = Instant.now()).toEntity())
    }

    override suspend fun prepay(event: LoanEvent, payment: MoneyTransaction) {
        database.withTransaction {
            addEvent(event)
            moneyRepository.saveTransaction(payment)
        }
    }

    override suspend fun undoEvent(event: LoanEvent, withEntry: Boolean) {
        database.withTransaction {
            if (withEntry) prepaymentEntry(event)?.let { transactionDao.deleteById(it.id) }
            loanDao.deleteEventById(event.id)
        }
    }

    override suspend fun prepaymentEntry(event: LoanEvent): MoneyTransaction? =
        if (event.kind != LoanEventKind.PREPAYMENT) {
            null
        } else {
            transactionDao.getExtraLoanPayments(event.loanDocumentId, event.date).firstOrNull { it.amountMinor == event.amountMinor }?.toDomain()
        }

    override suspend fun close(documentId: Long, date: LocalDate, payment: MoneyTransaction?) {
        database.withTransaction {
            loanDao.setClosedOn(documentId, date)
            payment?.let { moneyRepository.saveTransaction(it) }
        }
    }

    override suspend fun reopen(documentId: Long, withEntry: Boolean) {
        database.withTransaction {
            if (withEntry) closingEntry(documentId)?.let { transactionDao.deleteById(it.id) }
            loanDao.setClosedOn(documentId, null)
        }
    }

    override suspend fun closingEntry(documentId: Long): MoneyTransaction? {
        val closedOn = loanDao.getByDocument(documentId)?.closedOn ?: return null
        // A prepayment made on the same day has its own entry.
        val prepaid = loanDao.getEvents(documentId).filter { it.date == closedOn }.mapNotNull { it.amountMinor }
        return transactionDao.getExtraLoanPayments(documentId, closedOn).firstOrNull { it.amountMinor !in prepaid }?.toDomain()
    }

    override fun observeDues(today: LocalDate): Flow<List<MoneyDue>> =
        combine(observeLoans(), transactionDao.observeEmiPayments()) { loans, payments ->
            MoneyDues.loanDuesIn(loans, payments.map { it.toDomain() }, today.plusMonths(DUE_MONTHS), today)
        }.flowOn(Dispatchers.Default)

    override suspend fun getDuesUntil(to: LocalDate, today: LocalDate): List<MoneyDue> = database.withTransaction {
        MoneyDues.loanDuesIn(allRecords(), transactionDao.getEmiPayments().map { it.toDomain() }, to, today)
    }

    override suspend fun recordAutoDebits(today: LocalDate, now: Instant): Int = database.withTransaction {
        var recorded = 0
        val paid = transactionDao.getEmiPayments().mapNotNullTo(HashSet()) { payment ->
            payment.dueDate?.let { payment.documentId to YearMonth.from(it) }
        }
        for (record in allRecords()) {
            val loan = record.loan
            if (!loan.autoDebit) continue
            val from = loan.autoRecordedThrough?.plusDays(1)?.let { maxOf(it, loan.trackedFrom) } ?: loan.trackedFrom
            val emis = record.plan.installments.filter { it.dueDate in from..today }
            if (emis.isEmpty()) continue
            for (emi in emis) {
                if (loan.documentId to YearMonth.from(emi.dueDate) in paid) continue
                // Its own creation time each, as for bills (D160).
                val createdAt = now.plusMillis(recorded.toLong())
                transactionDao.insert(
                    MoneyTransactionEntity(
                        kind = TransactionKind.EXPENSE,
                        amountMinor = emi.amountMinor,
                        currencyCode = loan.currencyCode,
                        date = emi.dueDate,
                        categoryId = record.categoryId,
                        accountId = loan.accountId,
                        toAccountId = null,
                        personId = record.personId,
                        documentId = loan.documentId,
                        note = record.title,
                        createdAt = createdAt,
                        updatedAt = createdAt,
                        dueDate = emi.dueDate,
                        principalMinor = emi.principalMinor,
                        interestMinor = emi.interestMinor,
                    ),
                )
                recorded++
            }
            loanDao.setAutoRecordedThrough(loan.documentId, emis.last().dueDate)
        }
        recorded
    }

    override suspend fun markReminded(documentIds: Collection<Long>, day: LocalDate) = loanDao.setRemindedOn(documentIds, day)

    /** Validates [loan], puts its first EMI on the due day and drops a "Paid with" deleted since. */
    private suspend fun checked(loan: Loan): Loan {
        require(loan.principalMinor > 0) { "The amount borrowed must be more than 0" }
        require(loan.emiMinor > 0) { "The EMI must be more than 0" }
        require(loan.annualRateBps in 0..Loan.MAX_RATE_BPS) { "Rate ${loan.annualRateBps} is out of range" }
        require(loan.tenureMonths in 1..Loan.MAX_TENURE_MONTHS) { "Tenure ${loan.tenureMonths} is out of range" }
        require(loan.dueDay in 1..LAST_DUE_DAY) { "Due day ${loan.dueDay} is not in 1..$LAST_DUE_DAY" }
        val currency = requireNotNull(Money.currencyOrNull(loan.currencyCode)) { "Unknown currency ${loan.currencyCode}" }
        return loan.copy(
            currencyCode = currency.currencyCode,
            firstEmiDate = CardBillDates.dueIn(YearMonth.from(loan.firstEmiDate), loan.dueDay),
            accountId = loan.accountId?.takeIf { accountDao.getById(it) != null },
            remindDaysBefore = loan.remindDaysBefore?.coerceIn(0, Commitment.MAX_REMIND_DAYS_BEFORE),
        )
    }

    private companion object {
        const val LAST_DUE_DAY = 31

        /** How far ahead the coming EMIs are worked out, as for bills. */
        const val DUE_MONTHS = 13L
    }
}
