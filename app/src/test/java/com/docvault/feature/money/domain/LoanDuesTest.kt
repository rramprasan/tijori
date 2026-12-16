package com.docvault.feature.money.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** EMIs as dues, what is typed about a loan, and what a prepayment or a new rate would do. */
class LoanDuesTest {

    private val today = LocalDate.of(2026, 12, 16)

    private fun record(
        events: List<LoanEvent> = emptyList(),
        trackedFrom: LocalDate = LocalDate.of(2026, 11, 5),
        closedOn: LocalDate? = null,
        autoDebit: Boolean = false,
    ) = LoanRecord(
        loan = Loan(
            documentId = 7,
            loanType = LoanType.HOME,
            principalMinor = 30_00_000_00,
            currencyCode = "INR",
            annualRateBps = 850,
            tenureMonths = 240,
            firstEmiDate = LocalDate.of(2025, 1, 5),
            emiMinor = 26_035_00,
            autoDebit = autoDebit,
            trackedFrom = trackedFrom,
            closedOn = closedOn,
        ),
        events = events,
        title = "Home loan",
    )

    private fun payment(dueDate: LocalDate, commitmentId: Long? = null) = MoneyTransaction(
        id = 1,
        kind = TransactionKind.EXPENSE,
        amountMinor = 26_035_00,
        currencyCode = "INR",
        date = dueDate,
        documentId = 7,
        commitmentId = commitmentId,
        dueDate = dueDate,
        principalMinor = 5_000_00,
        interestMinor = 21_035_00,
    )

    private fun dues(record: LoanRecord, vararg payments: MoneyTransaction) =
        MoneyDues.loanDuesIn(listOf(record), payments.toList(), LocalDate.of(2027, 1, 31), today)

    @Test
    fun `only EMIs since the loan was added are dues`() {
        assertEquals(
            listOf(LocalDate.of(2026, 11, 5), LocalDate.of(2026, 12, 5), LocalDate.of(2027, 1, 5)),
            dues(record()).map { it.dueDate },
        )
    }

    @Test
    fun `a payment settles the EMI of its month`() {
        val dues = dues(record(), payment(LocalDate.of(2026, 11, 9)))
        assertEquals(listOf(DueStatus.PAID, DueStatus.OVERDUE), dues.take(2).map { it.status })
        assertTrue(dues[2].isPending)
    }

    @Test
    fun `a bill's payment with the same document doesn't settle an EMI`() {
        assertEquals(DueStatus.OVERDUE, dues(record(), payment(LocalDate.of(2026, 11, 5), commitmentId = 3)).first().status)
    }

    @Test
    fun `an EMI carries its amount, split and loan, with an id no bill has`() {
        val due = dues(record()).first()
        assertEquals(7L, due.loanDocumentId)
        assertEquals(-7L, due.commitment.id)
        assertEquals(26_035_00L, due.commitment.amountMinor)
        val emi = requireNotNull(due.emi)
        assertEquals(26_035_00L, emi.principalMinor + emi.interestMinor)
        assertEquals(23, emi.number)
    }

    @Test
    fun `a closed loan has nothing left to pay`() {
        val closed = record(closedOn = LocalDate.of(2026, 12, 10))
        assertEquals(listOf(LocalDate.of(2026, 11, 5)), dues(closed, payment(LocalDate.of(2026, 11, 5))).map { it.dueDate })
        assertTrue(closed.isOver(today))
        assertNull(closed.emiFrom(today))
    }

    @Test
    fun `the last EMI ends the loan`() {
        val last = record().plan.installments.last().dueDate
        assertTrue(!record().isOver(last))
        assertTrue(record().isOver(last.plusDays(1)))
    }

    // --- LoanInput ---

    @Test
    fun `rates are typed with up to two decimals`() {
        assertEquals(875, LoanInput.parseRate("8.75"))
        assertEquals(875, LoanInput.parseRate(" 8,75 "))
        assertEquals(800, LoanInput.parseRate("8."))
        assertEquals(0, LoanInput.parseRate("0"))
        assertEquals(10_000, LoanInput.parseRate("100"))
        listOf("", ".", "8.755", "101", "8.7.5", "-1").forEach { assertNull(it, LoanInput.parseRate(it)) }
    }

    @Test
    fun `rates are shown without needless zeros`() {
        assertEquals(listOf("8.75", "8.5", "9", "10", "0", "0.05"), listOf(875, 850, 900, 1000, 0, 5).map(LoanInput::rateText))
    }

    @Test
    fun `a running loan is followed from its next EMI`() {
        val first = LocalDate.of(2025, 1, 5)
        assertEquals(LocalDate.of(2027, 1, 5), LoanInput.trackedFrom(null, first, 5, today))
        assertEquals(today, LoanInput.trackedFrom(null, LocalDate.of(2025, 1, 16), 16, today))
        assertEquals(LocalDate.of(2026, 12, 31), LoanInput.trackedFrom(null, LocalDate.of(2025, 2, 28), 31, today))
        val later = LocalDate.of(2027, 3, 1)
        assertEquals(later, LoanInput.trackedFrom(null, later, 1, today))
    }

    @Test
    fun `moving the EMI date keeps the months that are followed`() {
        val stored = record().loan
        assertEquals(LocalDate.of(2026, 11, 20), LoanInput.trackedFrom(stored, LocalDate.of(2025, 1, 20), 20, today))
        // Nothing was followed yet: as for a new loan.
        val future = record(trackedFrom = LocalDate.of(2027, 1, 5)).loan
        assertEquals(LocalDate.of(2026, 12, 20), LoanInput.trackedFrom(future, LocalDate.of(2025, 1, 20), 20, today))
    }

    // --- LoanComparison ---

    @Test
    fun `a closed loan shows only the EMIs that were paid`() {
        val closed = record(closedOn = LocalDate.of(2026, 12, 5))
        val november = payment(LocalDate.of(2026, 11, 5))
        // 22 before it was added, and November; December was never paid.
        assertEquals(23, MoneyDues.shownInstallments(closed, dues(closed, november)).size)
        assertEquals(22, MoneyDues.shownInstallments(closed, dues(closed)).size)
        assertEquals(240, MoneyDues.shownInstallments(record(), dues(record())).size)
    }

    private fun prepay(mode: PrepayMode, amountMinor: Long = 2_00_000_00, emi: Long? = null) =
        LoanEvent(loanDocumentId = 7, date = today, kind = LoanEventKind.PREPAYMENT, amountMinor = amountMinor, mode = mode, newEmiMinor = emi)

    private fun rate(bps: Int, mode: PrepayMode) =
        LoanEvent(loanDocumentId = 7, date = today, kind = LoanEventKind.RATE_CHANGE, newRateBps = bps, mode = mode)

    @Test
    fun `a prepayment ends the loan sooner or lowers the EMI`() {
        val sooner = requireNotNull(LoanComparison.of(record(), prepay(PrepayMode.REDUCE_TENURE)))
        val lower = requireNotNull(LoanComparison.of(record(), prepay(PrepayMode.REDUCE_EMI)))
        assertTrue(sooner.emisSaved > 0)
        assertEquals(26_035_00L, sooner.emiMinor)
        assertEquals(0, lower.emisSaved)
        assertTrue(lower.emiMinor < 26_035_00L)
        // Keeping the EMI always saves more.
        assertTrue(sooner.interestSavedMinor > lower.interestSavedMinor)
        assertTrue(lower.interestSavedMinor > 0)
    }

    @Test
    fun `the bank's own EMI is used`() {
        assertEquals(24_000_00L, LoanComparison.of(record(), prepay(PrepayMode.REDUCE_EMI, emi = 24_000_00))?.emiMinor)
    }

    @Test
    fun `a higher rate makes the loan longer or the EMI higher`() {
        val longer = requireNotNull(LoanComparison.of(record(), rate(900, PrepayMode.REDUCE_TENURE)))
        val higher = requireNotNull(LoanComparison.of(record(), rate(900, PrepayMode.REDUCE_EMI)))
        assertTrue(longer.emisSaved < 0)
        assertTrue(longer.interestSavedMinor < 0)
        assertTrue(higher.emiMinor > 26_035_00L)
        assertEquals(0, higher.emisSaved)
    }

    @Test
    fun `nothing to compare when the EMI no longer covers the interest`() {
        assertNull(LoanComparison.of(record(), rate(1_500, PrepayMode.REDUCE_TENURE)))
        assertNotNull(LoanComparison.of(record(), rate(1_500, PrepayMode.REDUCE_EMI)))
    }
}
