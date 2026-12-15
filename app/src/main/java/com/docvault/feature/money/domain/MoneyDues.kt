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

    /** The pending dues as the Money tab lists them (D172): each group oldest first, empty ones left out. */
    fun dueList(dues: List<MoneyDue>, today: LocalDate, defaultDaysBefore: Int): Map<DueGroup, List<MoneyDue>> =
        dues.filter { it.isPending }
            .mapNotNull { due -> groupOf(due, today, defaultDaysBefore)?.let { it to due } }
            .groupBy({ it.first }, { it.second })
            .toSortedMap()

    private fun groupOf(due: MoneyDue, today: LocalDate, defaultDaysBefore: Int): DueGroup? = when {
        due.status == DueStatus.OVERDUE -> DueGroup.OVERDUE
        due.dueDate < today.plusDays(WEEK_DAYS) -> DueGroup.THIS_WEEK
        YearMonth.from(due.dueDate) == YearMonth.from(today) -> DueGroup.LATER_THIS_MONTH
        due.isOpen && due.remindFrom(defaultDaysBefore) <= today -> DueGroup.COMING_UP
        else -> null
    }

    fun total(dues: List<MoneyDue>, currencyCode: String): BillTotal {
        val known = dues.filter { it.commitment.fixedAmountMinor != null && it.commitment.currencyCode == currencyCode }
        return BillTotal(known.sumOf { it.commitment.fixedAmountMinor ?: 0 }, dues.size, dues.size - known.size)
    }

    /**
     * What [commitments] cost in a month: active ones that haven't ended, the non-monthly ones
     * spread over their months (a yearly one divided by 12).
     */
    fun monthlyTotal(commitments: List<Commitment>, currencyCode: String, today: LocalDate): BillTotal {
        val running = commitments.filter { it.isActive && nextOnOrAfter(it, today) != null }
        val known = running.filter { it.fixedAmountMinor != null && it.currencyCode == currencyCode }
        // Added up per year first, so thirds and twelfths aren't rounded one by one.
        val perYear = known.sumOf { (it.fixedAmountMinor ?: 0) * (MONTHS_PER_YEAR / it.frequency.months) }
        return BillTotal((perYear + MONTHS_PER_YEAR / 2) / MONTHS_PER_YEAR, running.size, running.size - known.size)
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

    /** "This week" is today and the six days after it. */
    const val WEEK_DAYS = 7L
    private const val MONTHS_PER_YEAR = 12
}
