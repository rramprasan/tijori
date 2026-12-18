package com.docvault.feature.money.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

/** The month and year reports (section 17 part D). */
class MoneyReportsTest {

    private val december = YearMonth.of(2026, 12)
    private var nextId = 1L

    private fun entry(
        date: String,
        amount: Long,
        kind: TransactionKind = TransactionKind.EXPENSE,
        category: String? = null,
        person: String? = null,
        currency: String = "INR",
    ) = MoneyTransaction(
        id = nextId++, kind = kind, amountMinor = amount, currencyCode = currency, date = LocalDate.parse(date),
        categoryId = category?.let { it.hashCode().toLong() }, categoryName = category,
        personId = person?.let { it.hashCode().toLong() }, personName = person,
    )

    private fun income(date: String, amount: Long, category: String? = "Salary", person: String? = null) =
        entry(date, amount, TransactionKind.INCOME, category, person)

    private fun transfer(date: String, amount: Long) = entry(date, amount, TransactionKind.TRANSFER)

    private fun month(vararg entries: MoneyTransaction) = MoneyReports.month(december, entries.toList(), "INR")

    private fun year(vararg entries: MoneyTransaction) = MoneyReports.year(2026, entries.toList(), "INR")

    // --- Month ---

    @Test
    fun `a month adds up its first to its last day`() {
        val report = month(
            entry("2026-11-30", 1), entry("2026-12-01", 10), entry("2026-12-31", 20), entry("2027-01-01", 100),
            income("2026-12-15", 1_000),
        )
        assertEquals(30, report.totals.expenseMinor)
        assertEquals(1_000, report.totals.incomeMinor)
        assertEquals(970, report.totals.leftMinor)
        assertEquals(1, report.previous.expenseMinor)
        assertEquals(3, report.entryCount)
    }

    @Test
    fun `a card's purchases count and paying its bill doesn't count them again`() {
        val report = month(entry("2026-12-03", 500, category = "Shopping"), transfer("2026-12-10", 500))
        assertEquals(500, report.totals.expenseMinor)
        assertEquals(listOf("Shopping"), report.spending.map { it.name })
        assertEquals(2, report.entryCount)
    }

    @Test
    fun `a card bill counted as spending is a category`() {
        val report = month(entry("2026-12-10", 700, category = "Card bills"))
        assertEquals(700, report.totals.expenseMinor)
        assertEquals("Card bills", report.spending.single().name)
    }

    @Test
    fun `January is compared with December of the year before`() {
        val report = MoneyReports.month(YearMonth.of(2027, 1), listOf(entry("2026-12-31", 5), entry("2027-01-01", 7)), "INR")
        assertEquals(5, report.previous.expenseMinor)
        assertEquals(7, report.totals.expenseMinor)
    }

    @Test
    fun `categories keep those of last month so their changes add up`() {
        val report = month(
            entry("2026-12-01", 100, category = "Food"), entry("2026-12-02", 50, category = "Food"), entry("2026-12-02", 400, category = "Rent"),
            entry("2026-11-02", 400, category = "Rent"), entry("2026-11-03", 90, category = "Travel"), entry("2026-11-03", 20, category = "Food"),
        )
        assertEquals(listOf("Rent" to 400L, "Food" to 150L, "Travel" to 0L), report.spending.map { it.name to it.totalMinor })
        assertEquals(listOf(400L, 20L, 90L), report.spending.map { it.previousMinor })
        assertEquals(
            report.totals.expenseMinor - report.previous.expenseMinor,
            report.spending.sumOf { it.totalMinor - it.previousMinor },
        )
    }

    @Test
    fun `entries without a category are one line`() {
        val report = month(entry("2026-12-01", 100), entry("2026-12-02", 50), income("2026-12-02", 9, category = null))
        assertEquals(CategoryLine(null, null, null, null, 150), report.spending.single())
        assertEquals(9, report.income.single().totalMinor)
    }

    @Test
    fun `nothing is compared with an empty month`() {
        assertFalse(month(entry("2026-12-01", 100)).hasPrevious)
        assertFalse(month(entry("2026-12-01", 100), transfer("2026-11-01", 100)).hasPrevious)
        assertTrue(month(entry("2026-12-01", 100), income("2026-11-01", 100)).hasPrevious)
    }

    @Test
    fun `other currencies are counted but never added`() {
        val report = month(
            entry("2026-12-01", 100, category = "Food"), entry("2026-12-01", 999, category = "Food", currency = "USD"),
            entry("2026-12-01", 999, TransactionKind.TRANSFER, currency = "USD"), entry("2026-11-01", 999, currency = "USD"),
        )
        assertEquals(100, report.totals.expenseMinor)
        assertEquals(100, report.spending.single().totalMinor)
        assertEquals(1, report.totals.otherCurrencyCount)
        assertEquals(3, report.entryCount)
        assertFalse(report.hasPrevious)
    }

    @Test
    fun `people are sorted by spending with no one last and add up to the month`() {
        val report = month(
            entry("2026-12-01", 900), entry("2026-12-01", 100, person = "Asha"), entry("2026-12-02", 300, person = "Ravi"),
            income("2026-12-02", 5_000, person = "Asha"), entry("2026-11-02", 40, person = "Ravi"), entry("2026-11-02", 60, person = "Meena"),
            transfer("2026-12-04", 1),
        )
        assertEquals(listOf("Ravi", "Asha", "Meena", null), report.people.map { it.name })
        assertEquals(listOf(300L, 100L, 0L, 900L), report.people.map { it.spentMinor })
        assertEquals(listOf(40L, 0L, 60L, 0L), report.people.map { it.previousSpentMinor })
        assertEquals(listOf(0L, 5_000L, 0L, 0L), report.people.map { it.receivedMinor })
        assertEquals(report.totals.expenseMinor, report.people.sumOf { it.spentMinor })
    }

    // --- Year ---

    @Test
    fun `a year has twelve months that add up to it`() {
        val report = year(
            entry("2025-12-31", 1), entry("2026-01-01", 10), entry("2026-12-31", 20), entry("2027-01-01", 1),
            income("2026-06-15", 500), transfer("2026-06-16", 77), entry("2026-06-17", 5, currency = "USD"),
        )
        assertEquals(12, report.months.size)
        assertEquals(MonthBar(YearMonth.of(2026, 1), 0, 10), report.months.first())
        assertEquals(MonthBar(YearMonth.of(2026, 6), 500, 0), report.months[5])
        assertEquals(report.totals.expenseMinor, report.months.sumOf { it.expenseMinor })
        assertEquals(report.totals.incomeMinor, report.months.sumOf { it.incomeMinor })
        assertEquals(30, report.totals.expenseMinor)
        assertEquals(5, report.entryCount)
    }

    @Test
    fun `a year adds up its categories`() {
        val report = year(
            entry("2026-01-01", 10, category = "Food"), entry("2026-05-01", 15, category = "Food"), entry("2026-07-01", 20, category = "Rent"),
            income("2026-01-31", 100), income("2026-02-28", 100),
        )
        assertEquals(listOf("Food" to 25L, "Rent" to 20L), report.spending.map { it.name to it.totalMinor })
        assertEquals(listOf("Salary" to 200L), report.income.map { it.name to it.totalMinor })
    }

    @Test
    fun `a chart ends at a round number that holds its tallest bar`() {
        assertEquals(1, MoneyReports.chartTop(0))
        assertEquals(1, MoneyReports.chartTop(1))
        assertEquals(10_000, MoneyReports.chartTop(10_000))
        assertEquals(15_000, MoneyReports.chartTop(10_001))
        assertEquals(10_000_000, MoneyReports.chartTop(8_500_000))
        assertEquals(100_000, MoneyReports.chartTop(99_999))
        for (max in listOf(7L, 42L, 101L, 999L, 4_230_001L, 987_654_321_012L)) {
            val top = MoneyReports.chartTop(max)
            assertTrue("$max: $top", top >= max && top <= 2 * max)
        }
    }

    // --- Periods ---

    @Test
    fun `a period covers a short month and a whole year`() {
        assertEquals(LocalDate.of(2028, 2, 29), ReportPeriod.Month(YearMonth.of(2028, 2)).to)
        assertEquals(LocalDate.of(2026, 1, 1), ReportPeriod.Year(2026).from)
        assertEquals(LocalDate.of(2026, 12, 31), ReportPeriod.Year(2026).to)
    }
}
