package com.docvault.feature.money.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/**
 * The figures come from outside the app: EMIs and the first month from published EMI calculators, the
 * rest from a separate calculation with exact fractions (section 17 part C session 1).
 */
class LoanScheduleTest {

    // ---- EMI ----

    @Test
    fun `EMI matches published calculators`() {
        assertEquals(26_035_00L, LoanSchedule.emi(THIRTY_LAKH, 850, 240, "INR"))
        assertEquals(26_511_00L, LoanSchedule.emi(THIRTY_LAKH, 875, 240, "INR"))
        assertEquals(25_845_00L, LoanSchedule.emi(THIRTY_LAKH, 840, 240, "INR"))
    }

    @Test
    fun `EMI is in whole rupees, and in cents elsewhere`() {
        assertEquals(26_034_70L, LoanSchedule.emi(THIRTY_LAKH, 850, 240, "USD"))
        assertEquals(3_333_00L, LoanSchedule.emi(10_000_00, 0, 3, "INR"))
        assertEquals(3_333_33L, LoanSchedule.emi(10_000_00, 0, 3, "USD"))
    }

    @Test
    fun `EMI of a very small loan is never 0`() {
        assertEquals(4L, LoanSchedule.emi(1_00, 900, 36, "INR"))
    }

    // ---- Plain schedule ----

    @Test
    fun `30 lakh at 8,5 percent over 20 years`() {
        val plan = LoanSchedule.of(homeLoan(), emptyList())

        assertEquals(
            LoanInstallment(1, FIRST_EMI, 26_035_00, 4_785_00, 21_250_00, 29_95_215_00),
            plan.installments.first(),
        )
        assertEquals(240, plan.installments.size)
        assertEquals(LocalDate.of(2044, 12, 5), plan.installments.last().dueDate)
        assertEquals(25_845_13L, plan.installments.last().amountMinor) // The rounding left over.
        assertEquals(32_48_210_13L, plan.totalInterestMinor)
        assertAddsUp(plan)
    }

    @Test
    fun `a no-cost EMI has no interest and the last one takes the leftover`() {
        val plan = LoanSchedule.of(homeLoan(principal = 10_000_00, rateBps = 0, months = 3, first = LocalDate.of(2025, 1, 31)), emptyList())

        assertEquals(listOf(3_333_00L, 3_333_00L, 3_334_00L), plan.installments.map { it.amountMinor })
        assertEquals(0L, plan.totalInterestMinor)
        assertAddsUp(plan)
    }

    @Test
    fun `due day 31 is the last day of shorter months`() {
        val plan = LoanSchedule.of(homeLoan(first = LocalDate.of(2027, 12, 31), months = 5), emptyList())

        assertEquals(
            listOf("2027-12-31", "2028-01-31", "2028-02-29", "2028-03-31", "2028-04-30"),
            plan.installments.map { it.dueDate.toString() },
        )
    }

    @Test
    fun `a bank's EMI that is a little low adds EMIs`() {
        val plan = LoanSchedule.of(homeLoan(emi = 25_900_00), emptyList())

        assertEquals(243, plan.installments.size)
        assertEquals(33_910_36L, plan.installments.last().amountMinor)
        assertEquals(33_01_710_36L, plan.totalInterestMinor)
        assertAddsUp(plan)
    }

    @Test
    fun `an EMI below the interest never ends`() {
        val plan = LoanSchedule.of(homeLoan(emi = 20_000_00), emptyList())

        assertTrue(plan.neverEnds)
        assertEquals(0, plan.installments.size)
        assertEquals(THIRTY_LAKH, plan.owedAtEndMinor)
    }

    // ---- Prepayments ----

    @Test
    fun `prepaying 2 lakh with the same EMI ends the loan sooner`() {
        val plan = LoanSchedule.of(homeLoan(), listOf(prepayment("2026-06-05", 2_00_000_00, PrepayMode.REDUCE_TENURE)))

        assertEquals(LoanStep(plan.steps.single().event, 2_00_000_00, 27_08_483_04, 26_035_00), plan.steps.single())
        assertEquals(208, plan.installments.size)
        assertEquals(4_347_40L, plan.installments.last().amountMinor)
        assertEquals(25_93_592_40L, plan.totalInterestMinor)
        assertAddsUp(plan)
    }

    @Test
    fun `prepaying 2 lakh with the same tenure lowers the EMI`() {
        val plan = LoanSchedule.of(homeLoan(), listOf(prepayment("2026-06-05", 2_00_000_00, PrepayMode.REDUCE_EMI)))

        assertEquals(24_244_00L, plan.steps.single().emiMinor)
        assertEquals(240, plan.installments.size)
        assertEquals(30_51_006_49L, plan.totalInterestMinor)
        assertAddsUp(plan)
    }

    @Test
    fun `a prepayment between two EMIs splits that month's interest by days`() {
        val plan = LoanSchedule.of(homeLoan(), listOf(prepayment("2026-06-20", 2_00_000_00, PrepayMode.REDUCE_TENURE)))

        assertEquals(208, plan.installments.size)
        assertEquals(25_96_281_50L, plan.totalInterestMinor)
        assertAddsUp(plan)
    }

    @Test
    fun `prepaying everything ends the loan and takes no more than is owed`() {
        val plan = LoanSchedule.of(homeLoan(), listOf(prepayment("2025-03-10", THIRTY_LAKH, PrepayMode.REDUCE_TENURE)))

        assertEquals(3, plan.installments.size)
        assertEquals(29_85_543_08L, plan.steps.single().paidMinor)
        assertEquals(0L, plan.owedAtEndMinor)
        assertAddsUp(plan)
    }

    // ---- New rates ----

    @Test
    fun `a higher rate with the same EMI makes the loan longer`() {
        val plan = LoanSchedule.of(homeLoan(), listOf(newRate("2027-01-05", 900, PrepayMode.REDUCE_TENURE)))

        assertEquals(260, plan.installments.size)
        assertEquals(37_57_312_88L, plan.totalInterestMinor)
        assertAddsUp(plan)
    }

    @Test
    fun `a higher rate with the same tenure raises the EMI`() {
        val plan = LoanSchedule.of(homeLoan(), listOf(newRate("2027-01-05", 900, PrepayMode.REDUCE_EMI)))

        assertEquals(26_923_00L, plan.steps.single().emiMinor)
        assertEquals(240, plan.installments.size)
        assertEquals(34_39_171_96L, plan.totalInterestMinor)
        assertAddsUp(plan)
    }

    @Test
    fun `a lower rate with the same EMI ends the loan sooner`() {
        val plan = LoanSchedule.of(homeLoan(), listOf(newRate("2027-01-05", 800, PrepayMode.REDUCE_TENURE)))

        assertEquals(225, plan.installments.size)
        assertEquals(28_51_681_78L, plan.totalInterestMinor)
        assertAddsUp(plan)
    }

    @Test
    fun `a rate the EMI doesn't cover never ends`() {
        val plan = LoanSchedule.of(homeLoan(), listOf(newRate("2025-02-05", 1200, PrepayMode.REDUCE_TENURE)))

        assertTrue(plan.neverEnds)
        assertEquals(2, plan.installments.size)
        assertEquals(29_90_396_11L, plan.owedAtEndMinor)
    }

    @Test
    fun `several events count by date, with the bank's own EMI`() {
        val events = listOf(
            prepayment("2028-01-05", 1_00_000_00, PrepayMode.REDUCE_EMI).copy(id = 3, newEmiMinor = 25_000_00),
            prepayment("2026-06-20", 2_00_000_00, PrepayMode.REDUCE_TENURE).copy(id = 1),
            newRate("2027-01-05", 900, PrepayMode.REDUCE_EMI).copy(id = 2),
        )
        val plan = LoanSchedule.of(homeLoan(), events)

        assertEquals(listOf(1L, 2L, 3L), plan.steps.map { it.event.id })
        assertEquals(listOf(26_035_00L, 26_773_00L, 25_000_00L), plan.steps.map { it.emiMinor })
        assertEquals(218, plan.installments.size)
        assertEquals(28_11_166_28L, plan.totalInterestMinor)
        assertAddsUp(plan)
    }

    // ---- Progress and closing ----

    @Test
    fun `progress counts an EMI due that day as paid`() {
        val plan = LoanSchedule.of(homeLoan(), emptyList())

        val before = plan.progressOn(FIRST_EMI.minusDays(1))
        assertEquals(THIRTY_LAKH, before.owedMinor)
        assertEquals(0, before.emisPaid)
        assertEquals(240, before.emisLeft)

        val after = plan.progressOn(FIRST_EMI)
        assertEquals(29_95_215_00L, after.owedMinor)
        assertEquals(1, after.emisPaid)
        assertEquals(21_250_00L, after.interestPaidMinor)
        assertEquals(plan.totalInterestMinor - 21_250_00L, after.interestLeftMinor)
        assertEquals(LocalDate.of(2025, 2, 5), after.next?.dueDate)

        val end = plan.progressOn(LocalDate.of(2044, 12, 5))
        assertEquals(0L, end.owedMinor)
        assertEquals(0, end.emisLeft)
        assertNull(end.next)
    }

    @Test
    fun `a loan closed early has no EMIs or events after that`() {
        val loan = homeLoan().copy(closedOn = LocalDate.of(2026, 3, 20))
        val events = listOf(
            prepayment("2026-03-10", 1_00_000_00, PrepayMode.REDUCE_TENURE),
            prepayment("2026-04-10", 1, PrepayMode.REDUCE_TENURE),
        )
        val plan = LoanSchedule.of(loan, events)

        assertEquals(15, plan.installments.size)
        assertEquals(1, plan.steps.size)
        assertEquals(28_24_554_56L, plan.owedAtEndMinor)
        assertEquals(28_24_554_56L, plan.owedOn(LocalDate.of(2026, 3, 19)))
        assertEquals(0L, plan.owedOn(LocalDate.of(2026, 3, 20)))
        assertFalse(plan.neverEnds)
    }

    /** Every EMI = principal + interest, and what was paid back is what was borrowed. */
    private fun assertAddsUp(plan: LoanPlan) {
        plan.installments.forEach { assertEquals("EMI ${it.number}", it.amountMinor, it.principalMinor + it.interestMinor) }
        assertEquals(
            plan.loan.principalMinor,
            plan.installments.sumOf { it.principalMinor } + plan.steps.sumOf { it.paidMinor } + plan.owedAtEndMinor,
        )
        assertEquals(0L, plan.owedAtEndMinor)
        assertFalse(plan.neverEnds)
    }

    private fun homeLoan(
        principal: Long = THIRTY_LAKH,
        rateBps: Int = 850,
        months: Int = 240,
        first: LocalDate = FIRST_EMI,
        emi: Long = LoanSchedule.emi(principal, rateBps, months, "INR"),
    ) = Loan(
        documentId = 1,
        loanType = LoanType.HOME,
        principalMinor = principal,
        currencyCode = "INR",
        annualRateBps = rateBps,
        tenureMonths = months,
        firstEmiDate = first,
        emiMinor = emi,
    )

    private fun prepayment(date: String, amountMinor: Long, mode: PrepayMode) = LoanEvent(
        loanDocumentId = 1,
        date = LocalDate.parse(date),
        kind = LoanEventKind.PREPAYMENT,
        amountMinor = amountMinor,
        mode = mode,
    )

    private fun newRate(date: String, rateBps: Int, mode: PrepayMode) = LoanEvent(
        loanDocumentId = 1,
        date = LocalDate.parse(date),
        kind = LoanEventKind.RATE_CHANGE,
        newRateBps = rateBps,
        mode = mode,
    )

    private companion object {
        /** ₹30,00,000 in paise. */
        const val THIRTY_LAKH = 30_00_000_00L
        val FIRST_EMI: LocalDate = LocalDate.of(2025, 1, 5)
    }
}
