package com.docvault.feature.money.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** A credit card's bills (section 17 part D): statement on the 12th, due on the 2nd unless a test says otherwise. */
class CardBillsTest {

    private val today = LocalDate.of(2026, 12, 16)
    private val card = BilledCard(
        documentId = CARD, title = "HDFC Millennia", statementDay = 12, dueDay = 2, accountId = CARD_LABEL, trackedFrom = day(2026, 1, 1),
    )

    private fun day(year: Int, month: Int, day: Int): LocalDate = LocalDate.of(year, month, day)

    private fun statement(date: LocalDate, amount: Long, due: LocalDate = CardBills.dueDateOf(date, 12, 2), settled: Boolean = false) =
        CardStatement(CARD, date, due, amount, "INR", isSettled = settled)

    private fun transfer(date: LocalDate, amount: Long, id: Long = 1, currency: String = "INR") = MoneyTransaction(
        id = id, kind = TransactionKind.TRANSFER, amountMinor = amount, currencyCode = currency, date = date,
        accountId = BANK_LABEL, toAccountId = CARD_LABEL,
    )

    private fun markedPaid(date: LocalDate, due: LocalDate, amount: Long, kind: TransactionKind = TransactionKind.TRANSFER, id: Long = 1) =
        MoneyTransaction(
            id = id, kind = kind, amountMinor = amount, currencyCode = "INR", date = date, accountId = BANK_LABEL,
            toAccountId = CARD_LABEL.takeIf { kind == TransactionKind.TRANSFER }, documentId = CARD, dueDate = due,
        )

    private fun bills(
        statements: List<CardStatement> = emptyList(),
        payments: List<MoneyTransaction> = emptyList(),
        card: BilledCard = this.card,
        on: LocalDate = today,
    ) = CardBills.billsOf(card, statements, payments, on)

    // --- Dates ---

    @Test
    fun `the last statement is this month's from its day on`() {
        assertEquals(day(2026, 12, 12), CardBills.lastStatementOn(day(2026, 12, 12), 12))
        assertEquals(day(2026, 11, 12), CardBills.lastStatementOn(day(2026, 12, 11), 12))
        assertEquals(day(2025, 12, 12), CardBills.lastStatementOn(day(2026, 1, 1), 12))
    }

    @Test
    fun `a statement on the last day of the month follows the month's length`() {
        assertEquals(day(2026, 2, 28), CardBills.lastStatementOn(day(2026, 3, 30), 31))
        assertEquals(day(2026, 3, 31), CardBills.nextStatementAfter(day(2026, 2, 28), 31))
    }

    @Test
    fun `a bill is due on the first due day after the statement`() {
        assertEquals(day(2027, 1, 2), CardBills.dueDateOf(day(2026, 12, 12), statementDay = 12, dueDay = 2))
        assertEquals(day(2026, 12, 25), CardBills.dueDateOf(day(2026, 12, 5), statementDay = 5, dueDay = 25))
    }

    @Test
    fun `with the due day on the statement day the bill is due a month later`() {
        assertEquals(day(2027, 1, 12), CardBills.dueDateOf(day(2026, 12, 12), statementDay = 12, dueDay = 12))
    }

    // --- Asking for the amount ---

    @Test
    fun `a new statement asks for its amount`() {
        val bill = bills().single()
        assertTrue(bill.needsAmount)
        assertEquals(day(2026, 12, 12), bill.statementDate)
        assertEquals(day(2027, 1, 2), bill.dueDate)
        assertEquals(DueStatus.DUE, bill.statusOn(today))
        assertNull(bill.leftMinor)
    }

    @Test
    fun `the statement day itself asks for the new statement`() {
        assertEquals(day(2026, 12, 12), bills(on = day(2026, 12, 12)).single().statementDate)
        assertEquals(day(2026, 11, 12), bills(on = day(2026, 12, 11)).single().statementDate)
    }

    @Test
    fun `a statement that was due before the card was followed isn't asked for`() {
        val followed = card.copy(trackedFrom = day(2026, 12, 10))
        assertTrue(bills(card = followed, on = day(2026, 12, 11)).isEmpty())
        assertEquals(day(2026, 12, 12), bills(card = followed, on = day(2026, 12, 12)).single().statementDate)
    }

    @Test
    fun `a card that isn't followed yet asks only for a bill still to come`() {
        val unfollowed = card.copy(trackedFrom = null)
        assertEquals(1, bills(card = unfollowed, on = day(2027, 1, 2)).size)
        assertTrue(bills(card = unfollowed, on = day(2027, 1, 3)).isEmpty())
    }

    @Test
    fun `an amount not typed by the due date is overdue`() {
        assertEquals(DueStatus.OVERDUE, bills(on = day(2027, 1, 3)).single().statusOn(day(2027, 1, 3)))
    }

    @Test
    fun `without a statement or due day nothing is asked`() {
        assertTrue(bills(card = card.copy(statementDay = null)).isEmpty())
        assertTrue(bills(card = card.copy(dueDay = null)).isEmpty())
    }

    @Test
    fun `a typed statement isn't asked again, also after its day was changed`() {
        val typed = listOf(statement(day(2026, 12, 12), 12_400_00))
        assertEquals(listOf(false), bills(typed).map { it.needsAmount })
        assertEquals(listOf(false), bills(typed, card = card.copy(statementDay = 15)).map { it.needsAmount })
        assertEquals(listOf(false), bills(typed, card = card.copy(statementDay = 10)).map { it.needsAmount })
    }

    // --- Paying ---

    @Test
    fun `a typed amount is a due like any bill`() {
        val bill = bills(listOf(statement(day(2026, 12, 12), 12_400_00))).single()
        assertEquals(DueStatus.DUE, bill.statusOn(today))
        assertEquals(12_400_00L, bill.leftMinor)
        assertEquals(DueStatus.OVERDUE, bill.statusOn(day(2027, 1, 3)))
    }

    @Test
    fun `mark paid settles it`() {
        val typed = listOf(statement(day(2026, 12, 12), 12_400_00))
        val bill = bills(typed, listOf(markedPaid(today, day(2027, 1, 2), 12_400_00))).single()
        assertEquals(DueStatus.PAID, bill.statusOn(today))
        assertEquals(0L, bill.leftMinor)
        assertEquals(today, bill.lastPayment?.date)
    }

    @Test
    fun `a payment counted as spending settles it too`() {
        val typed = listOf(statement(day(2026, 12, 12), 12_400_00))
        val payment = markedPaid(today, day(2027, 1, 2), 12_400_00, TransactionKind.EXPENSE)
        assertEquals(DueStatus.PAID, bills(typed, listOf(payment)).single().statusOn(today))
    }

    @Test
    fun `paying a part leaves the rest due`() {
        val typed = listOf(statement(day(2026, 12, 12), 12_400_00))
        val bill = bills(typed, listOf(markedPaid(today, day(2027, 1, 2), 5_000_00))).single()
        assertEquals(DueStatus.DUE, bill.statusOn(today))
        assertEquals(7_400_00L, bill.leftMinor)
        val both = bills(typed, listOf(markedPaid(today, day(2027, 1, 2), 5_000_00), transfer(day(2026, 12, 20), 7_400_00, id = 2))).single()
        assertEquals(DueStatus.PAID, both.statusOn(today))
        assertEquals(2L, both.lastPayment?.id)
    }

    @Test
    fun `an ordinary transfer to the card pays the statement before it`() {
        val typed = listOf(statement(day(2026, 11, 12), 8_000_00), statement(day(2026, 12, 12), 12_400_00))
        val result = bills(typed, listOf(transfer(day(2026, 11, 20), 8_000_00)))
        assertEquals(listOf(DueStatus.PAID, DueStatus.DUE), result.map { it.statusOn(today) })
    }

    @Test
    fun `a transfer on the statement day is still for the one before`() {
        val typed = listOf(statement(day(2026, 11, 12), 8_000_00), statement(day(2026, 12, 12), 12_400_00))
        val result = bills(typed, listOf(transfer(day(2026, 12, 12), 8_000_00)))
        assertEquals(listOf(8_000_00L, 0L), result.map { it.paidMinor })
    }

    @Test
    fun `mark paid on the statement day is for the new one`() {
        val typed = listOf(statement(day(2026, 12, 12), 12_400_00))
        val bill = bills(typed, listOf(markedPaid(day(2026, 12, 12), day(2027, 1, 2), 12_400_00)), on = day(2026, 12, 12)).single()
        assertEquals(DueStatus.PAID, bill.statusOn(day(2026, 12, 12)))
    }

    @Test
    fun `a payment in another currency, or to another card, doesn't count`() {
        val typed = listOf(statement(day(2026, 12, 12), 12_400_00))
        assertEquals(0L, bills(typed, listOf(transfer(today, 12_400_00, currency = "USD"))).single().paidMinor)
        assertEquals(0L, bills(typed, listOf(transfer(today, 12_400_00).copy(toAccountId = 99))).single().paidMinor)
    }

    @Test
    fun `an EMI, a bill's payment and a refund aren't the card's payment`() {
        val paid = markedPaid(today, day(2027, 1, 2), 100, TransactionKind.EXPENSE)
        assertTrue(CardBills.isMarkedPayment(paid, CARD))
        assertEquals(false, CardBills.isMarkedPayment(paid.copy(principalMinor = 60, interestMinor = 40), CARD))
        assertEquals(false, CardBills.isMarkedPayment(paid.copy(commitmentId = 3), CARD))
        assertEquals(false, CardBills.isMarkedPayment(paid.copy(kind = TransactionKind.INCOME), CARD))
        assertEquals(false, CardBills.isMarkedPayment(paid.copy(dueDate = null), CARD))
    }

    // --- Nothing to pay, skipping, the next statement ---

    @Test
    fun `nothing to pay closes the statement`() {
        assertEquals(DueStatus.SKIPPED, bills(listOf(statement(day(2026, 12, 12), 0))).single().statusOn(today))
        val skipped = bills(listOf(statement(day(2026, 12, 12), 12_400_00, settled = true))).single()
        assertEquals(DueStatus.SKIPPED, skipped.statusOn(today))
    }

    @Test
    fun `typing the next statement ends an unpaid one`() {
        val november = statement(day(2026, 11, 12), 8_000_00)
        assertEquals(listOf(false, true), bills(listOf(november)).map { it.needsAmount })
        val result = bills(listOf(november, statement(day(2026, 12, 12), 20_400_00)))
        assertEquals(listOf(day(2026, 12, 12)), result.map { it.statementDate })
    }

    @Test
    fun `only the last statement is asked for after a long break`() {
        val result = bills(listOf(statement(day(2026, 8, 12), 0)))
        assertEquals(listOf(day(2026, 8, 12), day(2026, 12, 12)), result.map { it.statementDate })
    }

    // --- The Due list and the reminder ---

    @Test
    fun `dues carry what is left and the card's own id`() {
        val typed = listOf(statement(day(2026, 12, 12), 12_400_00))
        val due = CardBills.duesOf(listOf(card), typed, listOf(transfer(today, 400_00)), today, "INR").single()
        assertEquals(-CARD, due.commitment.id)
        assertEquals(12_000_00L, due.commitment.fixedAmountMinor)
        assertEquals(CARD, due.cardDocumentId)
        assertNull(due.loanDocumentId)
        assertTrue(due.isOpen)
        assertNull(due.payment)
    }

    @Test
    fun `a new statement has its own group in the list, an overdue one doesn't`() {
        val dues = CardBills.duesOf(listOf(card), emptyList(), emptyList(), today, "INR")
        assertEquals(setOf(DueGroup.NEW_STATEMENT), MoneyDues.dueList(dues, today, 3).keys)
        val late = day(2027, 1, 3)
        val overdue = CardBills.duesOf(listOf(card), emptyList(), emptyList(), late, "INR")
        assertEquals(setOf(DueGroup.OVERDUE), MoneyDues.dueList(overdue, late, 3).keys)
    }

    @Test
    fun `the total counts a new statement as unknown`() {
        val total = MoneyDues.total(CardBills.duesOf(listOf(card), emptyList(), emptyList(), today, "INR"), "INR")
        assertEquals(BillTotal(0, 1, 1), total)
    }

    @Test
    fun `the reminder finds the bill it is about`() {
        val typed = listOf(statement(day(2026, 11, 12), 8_000_00), statement(day(2026, 12, 12), 12_400_00))
        val all = bills(typed, listOf(transfer(day(2026, 11, 20), 8_000_00)))
        assertEquals(day(2026, 11, 12), CardBills.billDueOn(all, day(2026, 12, 2))?.statementDate)
        assertEquals(day(2026, 12, 12), CardBills.billDueOn(all, day(2027, 1, 2))?.statementDate)
        assertNull(CardBills.billDueOn(all, day(2027, 2, 2)))
    }

    private companion object {
        const val CARD = 7L
        const val CARD_LABEL = 70L
        const val BANK_LABEL = 71L
    }
}
