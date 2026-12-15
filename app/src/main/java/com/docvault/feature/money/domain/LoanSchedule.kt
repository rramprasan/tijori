package com.docvault.feature.money.domain

import com.docvault.feature.cards.domain.CardBillDates
import java.math.BigDecimal
import java.math.BigInteger
import java.math.MathContext
import java.math.RoundingMode
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

/** One EMI. [amountMinor] = [principalMinor] + [interestMinor]; [balanceMinor] is still owed after it. */
data class LoanInstallment(
    val number: Int,
    val dueDate: LocalDate,
    val amountMinor: Long,
    val principalMinor: Long,
    val interestMinor: Long,
    val balanceMinor: Long,
)

/**
 * A prepayment or rate change as the schedule applied it.
 * @property paidMinor what a prepayment took off the loan: never more than was owed. 0 for a new rate.
 * @property balanceMinor still owed right after it.
 * @property emiMinor the EMI from then on.
 */
data class LoanStep(val event: LoanEvent, val paidMinor: Long, val balanceMinor: Long, val emiMinor: Long)

/** Where a loan stands on a day, by its schedule. */
data class LoanProgress(
    val owedMinor: Long,
    val emisPaid: Int,
    val emisLeft: Int,
    val interestPaidMinor: Long,
    val interestLeftMinor: Long,
    /** The first EMI after that day; null when there is none left. */
    val next: LoanInstallment?,
)

/**
 * A loan's whole schedule, past and future.
 * @property owedAtEndMinor 0, unless the loan was closed early (then it is the principal that
 *   closing it paid) or it [neverEnds].
 * @property neverEnds the EMI doesn't even cover the interest: the schedule stops where that starts.
 */
data class LoanPlan(
    val loan: Loan,
    val installments: List<LoanInstallment>,
    val steps: List<LoanStep>,
    val owedAtEndMinor: Long,
    val neverEnds: Boolean,
) {
    val totalInterestMinor: Long get() = installments.sumOf { it.interestMinor }

    /** The principal still owed at the end of [date], an EMI due that day included. */
    fun owedOn(date: LocalDate): Long {
        if (loan.closedOn != null && date >= loan.closedOn) return 0
        val emi = installments.lastOrNull { it.dueDate <= date }
        val step = steps.lastOrNull { it.event.date <= date }
        return when {
            // On the same day the EMI comes first.
            step != null && (emi == null || step.event.date >= emi.dueDate) -> step.balanceMinor
            emi != null -> emi.balanceMinor
            else -> loan.principalMinor
        }
    }

    /** EMIs due up to and including [date] count as paid. */
    fun progressOn(date: LocalDate): LoanProgress {
        val (past, coming) = installments.partition { it.dueDate <= date }
        return LoanProgress(
            owedMinor = owedOn(date),
            emisPaid = past.size,
            emisLeft = coming.size,
            interestPaidMinor = past.sumOf { it.interestMinor },
            interestLeftMinor = coming.sumOf { it.interestMinor },
            next = coming.firstOrNull(),
        )
    }
}

/**
 * Works out the repayment schedule of a loan (section 17 part C): monthly on the reducing balance,
 * a month's interest = what is owed × yearly rate / 12, rounded half-up to the minor unit. Pure
 * Kotlin. Nothing here is stored; the schedule is worked out again each time.
 *
 * Prepayments and new rates ([LoanEvent]) are replayed by date. One between two EMIs splits that
 * month's interest by days; one on an EMI's date counts right after that EMI. There is always one
 * full month before the first EMI: what a bank charges for the days before that month ("pre-EMI
 * interest") isn't part of the schedule.
 */
object LoanSchedule {

    /**
     * The EMI that pays back [principalMinor] in [months]: `P·r·(1+r)^n / ((1+r)^n − 1)` with r =
     * yearly rate / 12. Rounded half-up: to whole rupees, as Indian banks do, and to the minor unit
     * in other currencies.
     */
    fun emi(principalMinor: Long, annualRateBps: Int, months: Int, currencyCode: String): Long {
        require(principalMinor > 0) { "Nothing to pay back" }
        require(months > 0) { "At least one EMI" }
        val principal = BigDecimal(principalMinor)
        val exact = if (annualRateBps == 0) {
            principal.divide(BigDecimal(months), PRECISION)
        } else {
            val rate = BigDecimal(annualRateBps).divide(BigDecimal(RATE_DIVISOR), PRECISION)
            val growth = (BigDecimal.ONE + rate).pow(months, PRECISION)
            principal.multiply(rate, PRECISION).multiply(growth, PRECISION).divide(growth - BigDecimal.ONE, PRECISION)
        }
        val unit = if (currencyCode == RUPEE) PAISE_PER_RUPEE else 1L
        val rounded = exact.divide(BigDecimal(unit), PRECISION).setScale(0, RoundingMode.HALF_UP).toLong() * unit
        // A very small loan over many months: an EMI of 0 would never pay it back.
        return if (rounded > 0) rounded else exact.setScale(0, RoundingMode.UP).toLong()
    }

    /** The schedule of [loan] with its [events], in any order. */
    fun of(loan: Loan, events: List<LoanEvent>): LoanPlan {
        val firstMonth = YearMonth.from(loan.firstEmiDate)
        fun dueDate(number: Int) = CardBillDates.dueIn(firstMonth.plusMonths(number - 1L), loan.dueDay)

        val waiting = ArrayDeque(
            events.filter { loan.closedOn == null || it.date <= loan.closedOn }
                .sortedWith(compareBy<LoanEvent> { it.date }.thenBy { it.id }),
        )
        val installments = mutableListOf<LoanInstallment>()
        val steps = mutableListOf<LoanStep>()
        var terms = Terms(loan.principalMinor, loan.annualRateBps, loan.emiMinor, lastNumber = loan.tenureMonths)
        var neverEnds = false
        var monthStart = dueDate(0)
        while (terms.owed > 0) {
            val number = installments.size + 1
            val due = dueDate(number)
            var month = MonthInterest(days = ChronoUnit.DAYS.between(monthStart, due))
            while (terms.owed > 0 && waiting.isNotEmpty() && waiting.first().date < due) {
                val event = waiting.removeFirst()
                // One from before the first month counts from its start.
                month = month.upTo(ChronoUnit.DAYS.between(monthStart, event.date).coerceAtLeast(0), terms)
                val owedBefore = terms.owed
                terms = terms.after(event, number, month, loan)
                steps += LoanStep(event, owedBefore - terms.owed, terms.owed, terms.emi)
            }
            if (terms.owed == 0L || (loan.closedOn != null && due > loan.closedOn)) break
            val next = installment(number, due, terms, month)
            if (next == null) {
                neverEnds = true
                break
            }
            installments += next
            terms = terms.copy(owed = next.balanceMinor)
            monthStart = due
        }
        return LoanPlan(loan, installments, steps, terms.owed, neverEnds)
    }

    /** EMI [number], or null when [terms] never pay the loan back. */
    private fun installment(number: Int, due: LocalDate, terms: Terms, month: MonthInterest): LoanInstallment? {
        val interest = month.total(terms)
        val all = terms.owed + interest
        val isLast = all <= terms.emi || (number >= terms.lastNumber && all <= 2 * terms.emi)
        val amount = if (isLast) all else terms.emi
        val principal = amount - interest
        if (principal <= 0 || number > MAX_EMIS) return null
        return LoanInstallment(number, due, amount, principal, interest, terms.owed - principal)
    }

    /**
     * How the loan is paid back from now on.
     * @property lastNumber the EMI that takes what rounding left over. The loan ends before it when
     *   the EMI pays it back sooner, and after it when more than one extra EMI is left over (the EMI
     *   was typed and is too low).
     */
    private data class Terms(val owed: Long, val rateBps: Int, val emi: Long, val lastNumber: Int) {

        /** [number] is the coming EMI and [month] its interest up to the event. */
        fun after(event: LoanEvent, number: Int, month: MonthInterest, loan: Loan): Terms {
            val changed = when (event.kind) {
                LoanEventKind.PREPAYMENT -> copy(owed = owed - (event.amountMinor ?: 0).coerceIn(0, owed))
                LoanEventKind.RATE_CHANGE -> copy(rateBps = event.newRateBps ?: rateBps)
            }
            if (changed.owed == 0L) return changed
            return when (event.mode) {
                PrepayMode.REDUCE_TENURE -> changed.copy(
                    emi = event.newEmiMinor ?: emi,
                    // A prepayment or a lower rate never makes the loan longer; a higher rate may.
                    lastNumber = if (changed.rateBps > rateBps) Int.MAX_VALUE else lastNumber,
                )
                PrepayMode.REDUCE_EMI -> {
                    // As many EMIs as were left before the event.
                    val left = emisLeft(number, month) ?: (loan.tenureMonths - number + 1).coerceAtLeast(1)
                    changed.copy(
                        emi = event.newEmiMinor ?: emi(changed.owed, changed.rateBps, left, loan.currencyCode),
                        lastNumber = number + left - 1,
                    )
                }
            }
        }

        /** How many EMIs these terms still need, EMI [number] included; null when they never pay it back. */
        private fun emisLeft(number: Int, month: MonthInterest): Int? {
            var terms = this
            var count = 0
            var interest = month
            while (terms.owed > 0) {
                val next = installment(number + count, LocalDate.MAX, terms, interest) ?: return null
                terms = terms.copy(owed = next.balanceMinor)
                interest = MonthInterest(days = 1) // A whole month at one balance: its length doesn't matter.
                count++
            }
            return count
        }
    }

    /**
     * The interest of one month, exact until it is rounded at the end.
     * @property untilDay how many of the month's [days] are in [sum], the sum of owed × rate × days.
     */
    private data class MonthInterest(val days: Long, val untilDay: Long = 0, val sum: BigInteger = BigInteger.ZERO) {

        /** The days up to [day] at [terms] added. */
        fun upTo(day: Long, terms: Terms): MonthInterest =
            copy(untilDay = day, sum = sum + BigInteger.valueOf(terms.owed) * BigInteger.valueOf(terms.rateBps * (day - untilDay)))

        /** The whole month, the rest of it at [terms], rounded half-up. */
        fun total(terms: Terms): Long {
            val divisor = BigInteger.valueOf(RATE_DIVISOR * days)
            val twice = BigInteger.valueOf(2)
            return ((upTo(days, terms).sum * twice + divisor) / (divisor * twice)).toLong()
        }
    }

    /** Hundredths of a percent a year → a fraction a month. */
    private const val RATE_DIVISOR = 12L * 10_000L
    private val PRECISION: MathContext = MathContext.DECIMAL128
    private const val RUPEE = "INR"
    private const val PAISE_PER_RUPEE = 100L

    /** A loan that needs more EMIs than this counts as never ending: twice the longest tenure. */
    private const val MAX_EMIS = 2 * Loan.MAX_TENURE_MONTHS
}
