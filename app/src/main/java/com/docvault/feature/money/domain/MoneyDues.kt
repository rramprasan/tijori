package com.docvault.feature.money.domain

import com.docvault.feature.cards.domain.CardBillDates
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

/**
 * Works out the dues of commitments (section 17 part B). Dues are never stored: each one follows
 * from the anchor month, the frequency and the due day, as with card bills ([CardBillDates]), so
 * a bill due on the 31st is due on 30 Nov and on 31 Dec again.
 *
 * A commitment has at most one due in a month, so a payment or a skip settles the due of its
 * **month** (D162). When the due day changes from the 5th to the 10th, a December paid on the 5th
 * stays paid.
 */
object MoneyDues {

    /** The due dates of [commitment] from [from] to [to] (inclusive), paused or not. */
    fun datesIn(commitment: Commitment, from: LocalDate, to: LocalDate): List<LocalDate> {
        val last = commitment.endDate?.let { minOf(it, to) } ?: to
        if (from > last) return emptyList()
        val first = YearMonth.from(commitment.anchorDate)
        val step = commitment.frequency.months.toLong()
        // The first due month in or after the month of `from`.
        val gap = ChronoUnit.MONTHS.between(first, YearMonth.from(from)).coerceAtLeast(0)
        var month = first.plusMonths((gap + step - 1) / step * step)
        return buildList {
            while (true) {
                val date = CardBillDates.dueIn(month, commitment.dueDay)
                if (date > last) break
                if (date >= from) add(date)
                month = month.plusMonths(step)
            }
        }
    }

    /** The first due on or after [from], or null when the commitment has ended by then. */
    fun nextOnOrAfter(commitment: Commitment, from: LocalDate): LocalDate? {
        val start = maxOf(from, commitment.anchorDate)
        // One month more than a step: this month's due may have passed already.
        return datesIn(commitment, start, start.plusMonths(commitment.frequency.months + 1L)).firstOrNull()
    }

    /**
     * The dues from [from] to [to] (inclusive) of every active commitment, oldest first.
     * @param payments transactions with a `commitmentId` and a `dueDate`; others are ignored.
     */
    fun duesIn(
        commitments: List<Commitment>,
        payments: List<MoneyTransaction>,
        skipped: List<SkippedDue>,
        from: LocalDate,
        to: LocalDate,
        today: LocalDate,
    ): List<MoneyDue> {
        val paid = HashMap<Pair<Long, YearMonth>, MoneyTransaction>()
        for (payment in payments) {
            val commitmentId = payment.commitmentId ?: continue
            val dueDate = payment.dueDate ?: continue
            paid.merge(commitmentId to YearMonth.from(dueDate), payment) { a, b -> if (b.date > a.date) b else a }
        }
        val skips = skipped.mapTo(HashSet()) { it.commitmentId to YearMonth.from(it.dueDate) }
        return commitments.filter { it.isActive }
            .flatMap { commitment ->
                datesIn(commitment, from, to).map { date ->
                    val key = commitment.id to YearMonth.from(date)
                    val payment = paid[key]
                    val status = when {
                        payment != null -> DueStatus.PAID
                        key in skips -> DueStatus.SKIPPED
                        else -> openStatus(commitment, date, today)
                    }
                    MoneyDue(commitment, date, status, payment)
                }
            }
            .sortedWith(compareBy<MoneyDue> { it.dueDate }.thenBy(String.CASE_INSENSITIVE_ORDER) { it.commitment.title })
    }

    private fun openStatus(commitment: Commitment, date: LocalDate, today: LocalDate): DueStatus {
        val willBeTaken = if (commitment.recordsItself) {
            // Unless that was done already and the payment was deleted since (it bounced).
            commitment.autoRecordedThrough.let { it == null || date > it }
        } else {
            // Without a fixed amount (D164) it waits for the user from its date on.
            commitment.autoDebit && date > today
        }
        return when {
            willBeTaken -> DueStatus.AUTO_DEBIT
            date < today -> DueStatus.OVERDUE
            else -> DueStatus.DUE
        }
    }
}
