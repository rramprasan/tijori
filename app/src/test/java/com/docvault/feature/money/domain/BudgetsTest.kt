package com.docvault.feature.money.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** Budgets (section 17 part D): what a budget has spent, and when "reached" is told. */
class BudgetsTest {

    private val today = LocalDate.of(2026, 12, 18)

    private fun budget(id: Long, name: String, limit: Long, currency: String = "INR", notifiedOn: String? = null) =
        Budget(categoryId = id, limitMinor = limit, currencyCode = currency, notifiedOn = notifiedOn?.let(LocalDate::parse), categoryName = name)

    private fun spent(id: Long?, amount: Long) = CategoryTotal(id, "c$id", null, null, amount, 1)

    @Test
    fun `spending comes from the category's total, nothing spent is 0`() {
        val progress = Budgets.progress(
            budgets = listOf(budget(1, "Food & dining", 8_000_00), budget(2, "Fuel", 3_000_00)),
            totals = listOf(spent(1, 6_200_00), spent(null, 500_00), spent(9, 1_000_00)),
            currencyCode = "INR",
        )
        assertEquals(listOf(1L, 2L), progress.map { it.budget.categoryId })
        assertEquals(6_200_00L, progress[0].spentMinor)
        assertEquals(1_800_00L, progress[0].leftMinor)
        assertEquals(0L, progress[0].overMinor)
        assertFalse(progress[0].isReached)
        assertEquals(0L, progress[1].spentMinor)
        assertEquals(3_000_00L, progress[1].leftMinor)
    }

    @Test
    fun `exactly the limit is reached, above it is over`() {
        val progress = Budgets.progress(
            budgets = listOf(budget(1, "Food", 8_000_00), budget(2, "Fuel", 3_000_00)),
            totals = listOf(spent(1, 8_000_00), spent(2, 3_150_00)),
            currencyCode = "INR",
        ).associateBy { it.budget.categoryId }
        assertTrue(progress.getValue(1).isReached)
        assertEquals(0L, progress.getValue(1).overMinor)
        assertEquals(0L, progress.getValue(1).leftMinor)
        assertTrue(progress.getValue(2).isReached)
        assertEquals(150_00L, progress.getValue(2).overMinor)
        assertEquals(1.05f, progress.getValue(2).fraction, 0.0001f)
    }

    @Test
    fun `the most used come first, then by name`() {
        val progress = Budgets.progress(
            budgets = listOf(budget(1, "rent", 100), budget(2, "Books", 100), budget(3, "Apps", 100), budget(4, "Zoo", 100)),
            totals = listOf(spent(1, 50), spent(4, 120)),
            currencyCode = "INR",
        )
        assertEquals(listOf("Zoo", "rent", "Apps", "Books"), progress.map { it.budget.categoryName })
    }

    @Test
    fun `a budget in another currency is left out`() {
        val progress = Budgets.progress(
            budgets = listOf(budget(1, "Food", 8_000_00), budget(2, "Fuel", 100_00, currency = "USD")),
            totals = listOf(spent(1, 100), spent(2, 200_00)),
            currencyCode = "INR",
        )
        assertEquals(listOf(1L), progress.map { it.budget.categoryId })
    }

    @Test
    fun `reached is told once a month`() {
        val progress = Budgets.progress(
            budgets = listOf(
                budget(1, "Not yet", 1_000),
                budget(2, "Never told", 1_000),
                budget(3, "Told last month", 1_000, notifiedOn = "2026-11-28"),
                budget(4, "Told this month", 1_000, notifiedOn = "2026-12-01"),
            ),
            totals = listOf(spent(1, 999), spent(2, 1_000), spent(3, 5_000), spent(4, 5_000)),
            currencyCode = "INR",
        )
        assertEquals(setOf(2L, 3L), Budgets.toNotify(progress, today).mapTo(HashSet()) { it.budget.categoryId })
        // The next month starts again.
        assertEquals(setOf(2L, 3L, 4L), Budgets.toNotify(progress, LocalDate.of(2027, 1, 2)).mapTo(HashSet()) { it.budget.categoryId })
    }

    @Test
    fun `a limit set below what was spent counts as told, a higher one can be told again`() {
        assertEquals(today, Budgets.notifiedOnAfterSave(limitMinor = 5_000, spentMinor = 6_000, today = today))
        assertEquals(today, Budgets.notifiedOnAfterSave(limitMinor = 6_000, spentMinor = 6_000, today = today))
        assertNull(Budgets.notifiedOnAfterSave(limitMinor = 7_000, spentMinor = 6_000, today = today))
    }

    @Test
    fun `notified counts for its own month only`() {
        val told = budget(1, "Food", 100, notifiedOn = "2026-12-31")
        assertTrue(told.notifiedIn(java.time.YearMonth.of(2026, 12)))
        assertFalse(told.notifiedIn(java.time.YearMonth.of(2027, 12)))
        assertFalse(budget(1, "Food", 100).notifiedIn(java.time.YearMonth.of(2026, 12)))
    }
}
