package com.docvault.feature.money.domain

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import java.time.Instant
import java.time.LocalDate
import javax.inject.Inject

/** Everything that falls due: bills and subscriptions (section 17 part B), EMIs (part C) and card bills (part D). */
class AllDues @Inject constructor(
    private val commitments: CommitmentRepository,
    private val loans: LoanRepository,
    private val cardBills: CardBillRepository,
) {
    /** As [CommitmentRepository.observeDues], oldest first. */
    fun observe(today: LocalDate): Flow<List<MoneyDue>> =
        combine(commitments.observeDues(today), loans.observeDues(today), cardBills.observeDues(today)) { bills, emis, cards ->
            (bills + emis + cards).sortedWith(MoneyDues.OLDEST_FIRST)
        }

    /** What Money reminds about: bills and EMIs. A card's bill has the reminder on its document (section 13). */
    suspend fun getRemindable(to: LocalDate, today: LocalDate): List<MoneyDue> =
        (commitments.getDuesUntil(to, today) + loans.getDuesUntil(to, today)).sortedWith(MoneyDues.OLDEST_FIRST)

    /**
     * Brings the records up to [today]: what the bank has taken by now, and which cards are followed.
     * Returns how many payments were recorded.
     */
    suspend fun catchUp(today: LocalDate, now: Instant): Int {
        cardBills.startTracking(today)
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
