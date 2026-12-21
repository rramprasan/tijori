package com.docvault.feature.money.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** Lend & borrow (section 17 part D): what is owed, repayments, settling and reminders. */
class DebtsTest {

    private val today = LocalDate.of(2026, 12, 21)

    private fun debt(
        id: Long,
        direction: DebtDirection = DebtDirection.LENT,
        amount: Long = 5_000_00,
        repaid: Long = 0,
        currency: String = "INR",
        date: String = "2026-12-03",
        remindOn: String? = null,
        remindedOn: String? = null,
        settledOn: String? = null,
    ) = Debt(
        id = id,
        direction = direction,
        name = "n$id",
        amountMinor = amount,
        repaidMinor = repaid,
        currencyCode = currency,
        date = LocalDate.parse(date),
        remindOn = remindOn?.let(LocalDate::parse),
        remindedOn = remindedOn?.let(LocalDate::parse),
        settledOn = settledOn?.let(LocalDate::parse),
    )

    @Test
    fun `totals add up what is left of open debts in Money's currency`() {
        val totals = Debts.totals(
            listOf(
                debt(1, amount = 5_000_00, repaid = 2_000_00),
                debt(2, amount = 1_000_00),
                debt(3, DebtDirection.BORROWED, amount = 2_000_00),
                // Settled ones and other currencies aren't counted.
                debt(4, amount = 9_000_00, settledOn = "2026-12-10"),
                debt(5, amount = 100_00, currency = "USD"),
            ),
            currencyCode = "INR",
        )
        assertEquals(4_000_00L, totals.owedToYouMinor)
        assertEquals(2, totals.owedToYouCount)
        assertEquals(2_000_00L, totals.youOweMinor)
        assertEquals(1, totals.youOweCount)
        assertEquals(1, totals.otherCurrencyCount)
        assertFalse(totals.isEmpty)
        assertTrue(Debts.totals(listOf(debt(4, settledOn = "2026-12-10")), "INR").isEmpty)
    }

    @Test
    fun `a repayment adds up and paying it all settles it`() {
        val part = Debts.repay(debt(1, amount = 5_000_00), 2_000_00, today)
        assertEquals(2_000_00L, part.repaidMinor)
        assertEquals(3_000_00L, part.leftMinor)
        assertFalse(part.isSettled)

        val all = Debts.repay(part, 3_000_00, today)
        assertEquals(0L, all.leftMinor)
        assertEquals(today, all.settledOn)
    }

    @Test
    fun `a repayment can't be 0 or more than what is left`() {
        val open = debt(1, amount = 5_000_00, repaid = 4_000_00)
        assertThrows(IllegalArgumentException::class.java) { Debts.repay(open, 0, today) }
        assertThrows(IllegalArgumentException::class.java) { Debts.repay(open, 1_000_01, today) }
    }

    @Test
    fun `settle closes it with what is left, and only that one can be reopened`() {
        val settled = Debts.settle(debt(1, amount = 5_000_00, repaid = 2_000_00), today)
        assertEquals(today, settled.settledOn)
        assertEquals(3_000_00L, settled.leftMinor)
        assertTrue(Debts.canReopen(settled))
        assertNull(Debts.reopen(settled).settledOn)

        // Paid in full: nothing to wait for.
        val paid = debt(2, amount = 1_000_00, repaid = 1_000_00, settledOn = "2026-12-20")
        assertFalse(Debts.canReopen(paid))
        assertEquals(paid, Debts.reopen(paid))
        // Settling one that is settled keeps its day.
        assertEquals(LocalDate.of(2026, 12, 20), Debts.settle(paid, today).settledOn)
    }

    @Test
    fun `a reminder comes once for its day, and again for a new day`() {
        assertFalse(debt(1).needsReminder(today))
        assertFalse(debt(1, remindOn = "2026-12-22").needsReminder(today))
        assertTrue(debt(1, remindOn = "2026-12-21").needsReminder(today))
        // A day the phone was off still reminds.
        assertTrue(debt(1, remindOn = "2026-12-15").needsReminder(today))
        assertFalse(debt(1, remindOn = "2026-12-15", remindedOn = "2026-12-16").needsReminder(today))
        assertTrue(debt(1, remindOn = "2026-12-20", remindedOn = "2026-12-16").needsReminder(today))
        // Settled: no reminder.
        assertFalse(debt(1, remindOn = "2026-12-15", settledOn = "2026-12-18").needsReminder(today))
        assertFalse(debt(1, remindOn = "2026-12-15", settledOn = "2026-12-18").isDue(today))
    }

    @Test
    fun `saving a new remind day reminds again, the same one doesn't`() {
        val stored = debt(1, remindOn = "2026-12-15", remindedOn = "2026-12-15")
        assertEquals(LocalDate.of(2026, 12, 15), Debts.saved(stored, stored.copy(name = "Ravi"), today).remindedOn)
        assertNull(Debts.saved(stored, stored.copy(remindOn = LocalDate.of(2026, 12, 28)), today).remindedOn)
        assertNull(Debts.saved(null, debt(0, remindOn = "2026-12-28", remindedOn = "2026-12-15"), today).remindedOn)
    }

    @Test
    fun `saving keeps settled right`() {
        // Paid in full by editing: settled today.
        assertEquals(today, Debts.saved(debt(1), debt(1, repaid = 5_000_00), today).settledOn)
        // A bigger amount opens one paid in full.
        val paid = debt(2, amount = 1_000_00, repaid = 1_000_00, settledOn = "2026-12-20")
        assertNull(Debts.saved(paid, paid.copy(amountMinor = 2_000_00), today).settledOn)
        assertEquals(LocalDate.of(2026, 12, 20), Debts.saved(paid, paid.copy(name = "Priya"), today).settledOn)
        // One closed with "Settle" stays closed.
        val closed = debt(3, amount = 1_000_00, repaid = 200_00, settledOn = "2026-12-19")
        assertEquals(LocalDate.of(2026, 12, 19), Debts.saved(closed, closed.copy(name = "Asha"), today).settledOn)
        // A new one isn't settled unless paid in full.
        assertNull(Debts.saved(null, debt(0), today).settledOn)
    }

    @Test
    fun `lists put the due ones first, then the newest, and settled the latest first`() {
        val debts = listOf(
            debt(1, date = "2026-12-01"),
            debt(2, date = "2026-12-10"),
            debt(3, date = "2026-11-01", remindOn = "2026-12-20"),
            debt(4, date = "2026-11-15", remindOn = "2026-12-18"),
            debt(5, date = "2026-12-12", remindOn = "2026-12-30"),
            debt(6, DebtDirection.BORROWED),
            debt(7, settledOn = "2026-12-05"),
            debt(8, settledOn = "2026-12-09"),
        )
        assertEquals(listOf(4L, 3L, 5L, 2L, 1L), Debts.open(debts, DebtDirection.LENT, today).map { it.id })
        assertEquals(listOf(6L), Debts.open(debts, DebtDirection.BORROWED, today).map { it.id })
        assertEquals(listOf(8L, 7L), Debts.settled(debts).map { it.id })
        assertEquals(listOf(4L, 3L), Debts.due(debts, today).map { it.id })
    }
}
