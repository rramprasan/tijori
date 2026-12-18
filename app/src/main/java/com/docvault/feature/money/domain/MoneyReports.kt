package com.docvault.feature.money.domain

import java.time.LocalDate
import java.time.YearMonth

/**
 * One category in a report. [categoryId] null = no category.
 * @property previousMinor the same category a month before; only a month's report fills it.
 */
data class CategoryLine(
    val categoryId: Long?,
    val name: String?,
    val iconKey: String?,
    val colorHex: String?,
    val totalMinor: Long,
    val previousMinor: Long = 0,
)

/** What was spent and received for one person. [personId] null = entries for no one. */
data class PersonLine(
    val personId: Long?,
    val name: String?,
    val spentMinor: Long,
    val previousSpentMinor: Long,
    val receivedMinor: Long,
)

/**
 * A month next to the one before it.
 * @property spending every category spent on in either month, largest this month first, so the
 *   changes add up to the change in the total.
 * @property people those with income or spending this month or spending the month before.
 * @property entryCount every entry of the month, also transfers and other currencies (the export has them all).
 */
data class MonthReport(
    val month: YearMonth,
    val totals: MoneyTotals,
    val previous: MoneyTotals,
    val spending: List<CategoryLine>,
    val income: List<CategoryLine>,
    val people: List<PersonLine>,
    val entryCount: Int,
) {
    /** Without anything in the month before, "more than November" says nothing. */
    val hasPrevious: Boolean get() = previous.incomeMinor > 0 || previous.expenseMinor > 0
}

/** One month of a year's chart. */
data class MonthBar(val month: YearMonth, val incomeMinor: Long, val expenseMinor: Long)

/** @property months always the twelve months, also the empty ones. */
data class YearReport(
    val year: Int,
    val totals: MoneyTotals,
    val months: List<MonthBar>,
    val spending: List<CategoryLine>,
    val income: List<CategoryLine>,
    val entryCount: Int,
)

/** Which entries a report and its export cover. */
sealed interface ReportPeriod {
    val from: LocalDate
    val to: LocalDate

    data class Month(val month: YearMonth) : ReportPeriod {
        override val from: LocalDate get() = month.atDay(1)
        override val to: LocalDate get() = month.atEndOfMonth()
    }

    data class Year(val year: Int) : ReportPeriod {
        override val from: LocalDate get() = LocalDate.of(year, 1, 1)
        override val to: LocalDate get() = LocalDate.of(year, 12, 31)
    }
}

/**
 * Adds up entries for the reports (section 17 part D), by the Money tab's rules: income and
 * expenses count, transfers don't, and only entries in Money's currency add up (D158). So a card
 * bill paid as a transfer isn't spending a second time (D142).
 */
object MoneyReports {

    /** @param entries those of [month] and of the month before; others are left out. */
    fun month(month: YearMonth, entries: List<MoneyTransaction>, currencyCode: String): MonthReport {
        val byMonth = entries.groupBy { YearMonth.from(it.date) }
        val current = byMonth[month].orEmpty()
        val previous = byMonth[month.minusMonths(1)].orEmpty()
        val counted = current.filter { it.currencyCode == currencyCode }
        val countedBefore = previous.filter { it.currencyCode == currencyCode }
        return MonthReport(
            month = month,
            totals = totals(current, currencyCode),
            previous = totals(previous, currencyCode),
            spending = categories(TransactionKind.EXPENSE, counted, countedBefore),
            income = categories(TransactionKind.INCOME, counted, countedBefore),
            people = people(counted, countedBefore),
            entryCount = current.size,
        )
    }

    /** @param entries those of [year]; others are left out. */
    fun year(year: Int, entries: List<MoneyTransaction>, currencyCode: String): YearReport {
        val own = entries.filter { it.date.year == year }
        val counted = own.filter { it.currencyCode == currencyCode }
        val byMonth = counted.groupBy { YearMonth.from(it.date) }
        return YearReport(
            year = year,
            totals = totals(own, currencyCode),
            months = (1..12).map { number ->
                val month = YearMonth.of(year, number)
                val ofMonth = byMonth[month].orEmpty()
                MonthBar(month, ofMonth.sumOf(TransactionKind.INCOME), ofMonth.sumOf(TransactionKind.EXPENSE))
            },
            spending = categories(TransactionKind.EXPENSE, counted),
            income = categories(TransactionKind.INCOME, counted),
            entryCount = own.size,
        )
    }

    /** A round number at or just above [maxMinor], for the top line of a chart; 1 for an empty one. */
    fun chartTop(maxMinor: Long): Long {
        if (maxMinor <= 0) return 1
        var unit = 1L
        while (maxMinor / unit >= 100) unit *= 10
        val units = (maxMinor + unit - 1) / unit // Rounded up: 1 to 100.
        return unit * ROUND_TOPS.first { it >= units }
    }

    private val ROUND_TOPS = listOf(1L, 2L, 5L, 10L, 15L, 20L, 30L, 40L, 50L, 60L, 80L, 100L)

    private fun totals(entries: List<MoneyTransaction>, currencyCode: String): MoneyTotals {
        val (counted, others) = entries.partition { it.currencyCode == currencyCode }
        return MoneyTotals(
            incomeMinor = counted.sumOf(TransactionKind.INCOME),
            expenseMinor = counted.sumOf(TransactionKind.EXPENSE),
            transactionCount = counted.size,
            otherCurrencyCount = others.count { it.kind != TransactionKind.TRANSFER },
        )
    }

    private fun categories(
        kind: TransactionKind,
        entries: List<MoneyTransaction>,
        before: List<MoneyTransaction> = emptyList(),
    ): List<CategoryLine> {
        val now = entries.filter { it.kind == kind }.groupBy { it.categoryId }
        val then = before.filter { it.kind == kind }.groupBy { it.categoryId }
        return (now.keys + then.keys).map { id ->
            val any = (now[id] ?: then.getValue(id)).first()
            CategoryLine(
                categoryId = id,
                name = any.categoryName,
                iconKey = any.categoryIconKey,
                colorHex = any.categoryColorHex,
                totalMinor = now[id].orEmpty().sumOf { it.amountMinor },
                previousMinor = then[id].orEmpty().sumOf { it.amountMinor },
            )
        }.sortedWith(compareByDescending<CategoryLine> { it.totalMinor }.thenByDescending { it.previousMinor }.thenBy { it.name })
    }

    /** Most spent first; "No one" is last, as it isn't a person. */
    private fun people(entries: List<MoneyTransaction>, before: List<MoneyTransaction>): List<PersonLine> {
        val now = entries.filter { it.kind != TransactionKind.TRANSFER }.groupBy { it.personId }
        val then = before.filter { it.kind == TransactionKind.EXPENSE }.groupBy { it.personId }
        return (now.keys + then.keys).map { id ->
            PersonLine(
                personId = id,
                name = (now[id] ?: then.getValue(id)).first().personName,
                spentMinor = now[id].orEmpty().sumOf(TransactionKind.EXPENSE),
                previousSpentMinor = then[id].orEmpty().sumOf(TransactionKind.EXPENSE),
                receivedMinor = now[id].orEmpty().sumOf(TransactionKind.INCOME),
            )
        }.sortedWith(compareBy<PersonLine> { it.personId == null }.thenByDescending { it.spentMinor }.thenByDescending { it.receivedMinor }.thenBy { it.name })
    }

    private fun List<MoneyTransaction>.sumOf(kind: TransactionKind): Long = sumOf { if (it.kind == kind) it.amountMinor else 0 }
}
