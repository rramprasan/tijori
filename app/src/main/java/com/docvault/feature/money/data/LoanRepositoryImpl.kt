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
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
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
) : LoanRepository {

    override fun observeLoans(): Flow<List<LoanRecord>> =
        combine(loanDao.observeAll(), loanDao.observeAllEvents()) { loans, events ->
            val byLoan = events.groupBy({ it.loanDocumentId }, { it.toDomain() })
            loans.map { LoanRecord(it.toDomain(), byLoan[it.documentId].orEmpty()) }
        }

    override fun observeLoan(documentId: Long): Flow<LoanRecord?> =
        combine(loanDao.observeByDocument(documentId), loanDao.observeEvents(documentId)) { loan, events ->
            loan?.let { LoanRecord(it.toDomain(), events.map(LoanEventEntity::toDomain)) }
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

    override suspend fun deleteEvent(id: Long) = loanDao.deleteEventById(id)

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
    }
}
