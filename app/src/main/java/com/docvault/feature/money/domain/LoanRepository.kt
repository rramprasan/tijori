package com.docvault.feature.money.domain

import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

/** Loans and their prepayments and rate changes (section 17 part C). A loan belongs to its document. */
interface LoanRepository {

    /** Every loan, closed ones too. */
    fun observeLoans(): Flow<List<LoanRecord>>

    fun observeLoan(documentId: Long): Flow<LoanRecord?>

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
     * Adds a prepayment or rate change and returns its id. The payment itself is a separate entry.
     * @throws IllegalArgumentException for a prepayment without an amount, a rate change without a
     *   rate, or an EMI ≤ 0.
     */
    suspend fun addEvent(event: LoanEvent): Long

    suspend fun deleteEvent(id: Long)
}
