package com.docvault.feature.money.domain

import kotlinx.coroutines.flow.Flow
import java.time.Instant
import java.time.LocalDate

/** Loans and their prepayments and rate changes (section 17 part C). A loan belongs to its document. */
interface LoanRepository {

    /** Every loan, closed ones too. */
    fun observeLoans(): Flow<List<LoanRecord>>

    fun observeLoan(documentId: Long): Flow<LoanRecord?>

    suspend fun getLoan(documentId: Long): LoanRecord?

    /**
     * Saves the loan details of [Loan.documentId] (a saved document). Switching auto-debit on later
     * starts with the EMIs from [today] on: older unpaid ones aren't recorded as paid.
     * @throws IllegalArgumentException for an amount or EMI ≤ 0, a rate, tenure or due day out of
     *   range, or an unknown currency.
     */
    suspend fun saveLoan(loan: Loan, today: LocalDate = LocalDate.now())

    /** Removes the loan details and events (the document left the Loans category). Its payments stay. */
    suspend fun deleteLoan(documentId: Long)

    /**
     * Records a prepayment: the [event] on the loan and its entry ([payment], all of it principal).
     * Nothing links the two later, so each can be deleted on its own.
     */
    suspend fun prepay(event: LoanEvent, payment: MoneyTransaction)

    /**
     * Takes back a prepayment or rate change. With [withEntry] the prepayment's entry goes too, if
     * there still is one with its date and amount ([prepaymentEntry]).
     */
    suspend fun undoEvent(event: LoanEvent, withEntry: Boolean)

    suspend fun prepaymentEntry(event: LoanEvent): MoneyTransaction?

    /** Closes a loan on [date]: no EMIs after it. [payment] is what closing it cost, or null for none. */
    suspend fun close(documentId: Long, date: LocalDate, payment: MoneyTransaction?)

    /** Takes back [close]. With [withEntry] its payment goes too ([closingEntry]). */
    suspend fun reopen(documentId: Long, withEntry: Boolean)

    suspend fun closingEntry(documentId: Long): MoneyTransaction?

    /**
     * Adds a prepayment or rate change and returns its id. The payment itself is a separate entry.
     * @throws IllegalArgumentException for a prepayment without an amount, a rate change without a
     *   rate, or an EMI ≤ 0.
     */
    suspend fun addEvent(event: LoanEvent): Long

    // --- EMI dues, worked out like those of bills ([MoneyDues.loanDuesIn]) ---

    /** Every EMI that isn't from before the loan was added, up to 13 months from [today]. */
    fun observeDues(today: LocalDate): Flow<List<MoneyDue>>

    suspend fun getDuesUntil(to: LocalDate, today: LocalDate): List<MoneyDue>

    /** As [CommitmentRepository.recordAutoDebits], each EMI split into principal and interest. */
    suspend fun recordAutoDebits(today: LocalDate, now: Instant = Instant.now()): Int

    /** A reminder was shown on [day] for these loans ([Loan.remindedOn]). */
    suspend fun markReminded(documentIds: Collection<Long>, day: LocalDate)
}
