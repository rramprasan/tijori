package com.docvault.feature.money.domain

import com.docvault.feature.cards.domain.CardBillDates
import java.math.BigDecimal
import java.time.LocalDate
import java.time.YearMonth

/** Turns what is typed about a loan into its fields, and back (section 17 part C). Pure Kotlin. */
object LoanInput {

    /** "8.75" or "8,75" → 875; null when it isn't a yearly rate from 0 to 100 with up to 2 decimals. */
    fun parseRate(text: String): Int? {
        val typed = text.trim().replace(',', '.')
        if (!typed.matches(RATE)) return null
        val rate = typed.removeSuffix(".").toBigDecimalOrNull() ?: return null
        return rate.movePointRight(2).intValueExact().takeIf { it <= Loan.MAX_RATE_BPS }
    }

    /** 875 → "8.75", 850 → "8.5", 900 → "9" */
    fun rateText(bps: Int): String {
        val rate = BigDecimal.valueOf(bps.toLong(), 2).stripTrailingZeros()
        return rate.toPlainString()
    }

    /**
     * From which EMI on a loan's EMIs are dues here ([Loan.trackedFrom]): the first one from
     * [today] on, as those before were paid before the loan was added. For a loan that is already
     * [stored] it stays the EMI of the same month, so moving the date never turns months that were
     * tracked into untracked ones, or the other way round.
     */
    fun trackedFrom(stored: Loan?, firstEmiDate: LocalDate, dueDay: Int, today: LocalDate): LocalDate {
        if (stored != null && stored.trackedFrom <= today) {
            return maxOf(CardBillDates.dueIn(YearMonth.from(stored.trackedFrom), dueDay), firstEmiDate)
        }
        if (firstEmiDate >= today) return firstEmiDate
        val month = YearMonth.from(today)
        return CardBillDates.dueIn(month, dueDay).takeIf { it >= today } ?: CardBillDates.dueIn(month.plusMonths(1), dueDay)
    }

    private val RATE = Regex("""\d{1,3}(\.\d{0,2})?""")
}
