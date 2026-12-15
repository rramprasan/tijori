package com.docvault.feature.money.domain

import kotlinx.coroutines.flow.Flow
import java.time.Instant
import java.time.LocalDate

/** Bills and subscriptions (section 17 part B) and their dues, which are worked out, never stored. */
interface CommitmentRepository {

    /** Every commitment by title, active ones first, with the names it points at. */
    fun observeCommitments(): Flow<List<Commitment>>

    suspend fun getCommitment(id: Long): Commitment?

    /**
     * Adds ([Commitment.id] 0) or updates a commitment and returns its id. Dues count from
     * [Commitment.anchorDate], also when it is in the past. For a stored one, [Commitment.isActive]
     * changes only with [setActive], and switching to recording by itself starts with the dues
     * from [today] on: older unpaid ones stay overdue instead of being recorded as paid.
     * @throws IllegalArgumentException for a blank title, an amount ≤ 0, no amount when it
     *   doesn't vary, an unknown currency, a due day outside 1–31, an end before the first due or
     *   an income category.
     */
    suspend fun saveCommitment(commitment: Commitment, today: LocalDate = LocalDate.now()): Long

    /**
     * Pauses or resumes. While paused there are no dues. Resuming starts again from [today]:
     * unpaid dues before it become skipped.
     */
    suspend fun setActive(id: Long, active: Boolean, today: LocalDate = LocalDate.now())

    /** Deletes a commitment; its payments stay as ordinary entries. */
    suspend fun deleteCommitment(id: Long)

    /** The dues from [from] to [to] (inclusive) of every active commitment, oldest first. */
    fun observeDues(from: LocalDate, to: LocalDate, today: LocalDate): Flow<List<MoneyDue>>

    /**
     * Every due of every active commitment from its first one to 13 months from [today]: what is
     * overdue, and at least one coming due of each, yearly ones too.
     */
    fun observeDues(today: LocalDate): Flow<List<MoneyDue>> = observeDues(LocalDate.of(1970, 1, 1), today.plusMonths(13), today)

    /** Every due up to [to], from each commitment's first one, oldest first. */
    suspend fun getDuesUntil(to: LocalDate, today: LocalDate): List<MoneyDue>

    /** The latest payment of a commitment (its amount is the hint for one that varies), or null. */
    suspend fun lastPayment(commitmentId: Long): MoneyTransaction?

    /** "Skip this time" (D161); [unskipDue] is its Undo. */
    suspend fun skipDue(commitmentId: Long, dueDate: LocalDate)

    suspend fun unskipDue(commitmentId: Long, dueDate: LocalDate)

    /**
     * Records the auto-debit payments whose date has come, dated on their due date, also for days
     * the phone was off. A due is recorded once at most, also when its payment is deleted later (D169).
     * Returns how many were recorded.
     */
    suspend fun recordAutoDebits(today: LocalDate, now: Instant = Instant.now()): Int

    /** A reminder was shown on [day] for these commitments ([Commitment.remindedOn]). */
    suspend fun markReminded(ids: Collection<Long>, day: LocalDate)
}
