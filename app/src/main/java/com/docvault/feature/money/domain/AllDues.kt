package com.docvault.feature.money.domain

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import java.time.Instant
import java.time.LocalDate
import javax.inject.Inject

/** Everything that falls due: bills and subscriptions (section 17 part B) and EMIs (part C). */
class AllDues @Inject constructor(
    private val commitments: CommitmentRepository,
    private val loans: LoanRepository,
) {
    /** As [CommitmentRepository.observeDues], oldest first. */
    fun observe(today: LocalDate): Flow<List<MoneyDue>> =
        combine(commitments.observeDues(today), loans.observeDues(today)) { bills, emis -> (bills + emis).sortedWith(MoneyDues.OLDEST_FIRST) }

    suspend fun getUntil(to: LocalDate, today: LocalDate): List<MoneyDue> =
        (commitments.getDuesUntil(to, today) + loans.getDuesUntil(to, today)).sortedWith(MoneyDues.OLDEST_FIRST)

    /** Records what the bank has taken by now. Returns how many payments were recorded. */
    suspend fun recordAutoDebits(today: LocalDate, now: Instant): Int {
        val bills = commitments.recordAutoDebits(today, now)
        // Every entry gets its own creation time: a merge tells them apart by it (D160).
        return bills + loans.recordAutoDebits(today, now.plusMillis(bills.toLong()))
    }

    suspend fun markReminded(dues: List<MoneyDue>, day: LocalDate) {
        val (emis, bills) = dues.partition { it.emi != null }
        commitments.markReminded(bills.mapTo(HashSet()) { it.commitment.id }, day)
        loans.markReminded(emis.mapNotNullTo(HashSet()) { it.loanDocumentId }, day)
    }
}
