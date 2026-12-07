package com.docvault.feature.cards.domain

import java.time.LocalDate
import java.time.YearMonth

/**
 * Credit card bill dates from the due day (1–28 or [Card.LAST_DAY_OF_MONTH], D116). The due day
 * is the anchor, so "last day of month" stays on the 28th / 30th / 31st and never drifts.
 */
object CardBillDates {

    /** The due date in [month]. */
    fun dueIn(month: YearMonth, dueDay: Int): LocalDate =
        if (dueDay >= Card.LAST_DAY_OF_MONTH) month.atEndOfMonth() else month.atDay(dueDay.coerceIn(1, month.lengthOfMonth()))

    /** The first due date on or after [from]. */
    fun nextDueOnOrAfter(from: LocalDate, dueDay: Int): LocalDate {
        val month = YearMonth.from(from)
        val thisMonth = dueIn(month, dueDay)
        return if (thisMonth >= from) thisMonth else dueIn(month.plusMonths(1), dueDay)
    }

    /** The due date in the month after the one of [due]. */
    fun followingDue(due: LocalDate, dueDay: Int): LocalDate = dueIn(YearMonth.from(due).plusMonths(1), dueDay)
}
