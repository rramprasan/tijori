package com.docvault.feature.money.domain

import com.docvault.feature.cards.domain.CardBillDates
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth

/**
 * A credit card statement as the user typed it (section 17 part D). A card has at most one in a month.
 * @property amountMinor what the bank asks for; 0 when there was nothing to pay.
 * @property dueDate worked out from the card's due day, or as printed on the statement.
 * @property isSettled nothing more is paid on it: "Nothing to pay" or "Skip this time".
 */
data class CardStatement(
    val cardDocumentId: Long,
    val date: LocalDate,
    val dueDate: LocalDate,
    val amountMinor: Long,
    val currencyCode: String,
    val isSettled: Boolean = false,
    val createdAt: Instant = Instant.EPOCH,
)

/**
 * A credit card as its bills see it. Title and person come from its document.
 * @property statementDay 1–28, or 31 for the last day of the month, like [dueDay] (D116).
 * @property accountId the card's "Paid with" label; null until something was paid with it.
 * @property trackedFrom the day Money started to follow the card: a statement that was due before
 *   it is never asked for. Null = not followed yet.
 * @property paymentIsSpending "Count the bill payment as spending" (D142).
 */
data class BilledCard(
    val documentId: Long,
    val title: String,
    val statementDay: Int?,
    val dueDay: Int?,
    val accountId: Long? = null,
    val personId: Long? = null,
    val personName: String? = null,
    val trackedFrom: LocalDate? = null,
    val paymentIsSpending: Boolean = false,
)

/**
 * One bill of a card: a statement with what was paid on it, or one whose amount the user still has
 * to type ([statement] null).
 */
data class CardBill(
    val card: BilledCard,
    val statementDate: LocalDate,
    val dueDate: LocalDate,
    val statement: CardStatement? = null,
    val payments: List<MoneyTransaction> = emptyList(),
) {
    val needsAmount: Boolean get() = statement == null

    val paidMinor: Long get() = payments.sumOf { it.amountMinor }

    /** What is left to pay, or null while the amount isn't known. */
    val leftMinor: Long? get() = statement?.let { (it.amountMinor - paidMinor).coerceAtLeast(0) }

    /** The newest payment. */
    val lastPayment: MoneyTransaction? get() = payments.maxWithOrNull(compareBy({ it.date }, { it.id }))

    fun statusOn(today: LocalDate): DueStatus = when {
        statement != null && statement.amountMinor > 0 && leftMinor == 0L -> DueStatus.PAID
        statement != null && (statement.isSettled || statement.amountMinor == 0L) -> DueStatus.SKIPPED
        dueDate < today -> DueStatus.OVERDUE
        else -> DueStatus.DUE
    }
}

/**
 * A card's money on a day, for its page.
 * @property bills its open and past bills, oldest first; see [CardBills.billsOf].
 * @property unbilledMinor the card's spending after [unbilledSince], in [currencyCode].
 * @property unbilledSince the last statement day; null without a statement day.
 */
data class CardMoney(
    val card: BilledCard,
    val bills: List<CardBill>,
    val currencyCode: String,
    val unbilledMinor: Long = 0,
    val unbilledSince: LocalDate? = null,
)

/**
 * Works out a credit card's bills (section 17 part D) from its statement and due day and from what
 * the user typed. Only the typed amounts are stored.
 *
 * A statement includes whatever is unpaid of the one before it. So only the newest one is ever open:
 * typing its amount ends an older unpaid bill, and only the newest amount is asked for.
 */
object CardBills {

    /** The last statement on or before [day]. */
    fun lastStatementOn(day: LocalDate, statementDay: Int): LocalDate {
        val month = YearMonth.from(day)
        val thisMonth = CardBillDates.dueIn(month, statementDay)
        return if (thisMonth <= day) thisMonth else CardBillDates.dueIn(month.minusMonths(1), statementDay)
    }

    fun nextStatementAfter(day: LocalDate, statementDay: Int): LocalDate = CardBillDates.nextDueOnOrAfter(day.plusDays(1), statementDay)

    /** The first due day after the statement, and never later than the next statement. */
    fun dueDateOf(statementDate: LocalDate, statementDay: Int, dueDay: Int): LocalDate =
        minOf(CardBillDates.nextDueOnOrAfter(statementDate.plusDays(1), dueDay), nextStatementAfter(statementDate, statementDay))

    /** The latest due date that can be typed for a statement: up to the next one, so due dates never overlap. */
    fun lastDueDateOf(statementDate: LocalDate, statementDay: Int?): LocalDate =
        if (statementDay == null) statementDate.plusMonths(1) else nextStatementAfter(statementDate, statementDay)

    /**
     * The bills of [card], oldest first: every statement that is paid or settled, the newest one, and
     * the last statement when its amount isn't typed yet.
     */
    fun billsOf(card: BilledCard, statements: List<CardStatement>, payments: List<MoneyTransaction>, today: LocalDate): List<CardBill> {
        val typed = statements.filter { it.cardDocumentId == card.documentId }.sortedBy { it.date }
        val paid = HashMap<CardStatement, MutableList<MoneyTransaction>>()
        for (payment in payments) {
            val statement = statementPaidBy(payment, card, typed) ?: continue
            if (payment.currencyCode == statement.currencyCode) paid.getOrPut(statement, ::mutableListOf) += payment
        }
        return buildList {
            for (statement in typed) {
                val bill = CardBill(card, statement.date, statement.dueDate, statement, paid[statement].orEmpty())
                val open = bill.statusOn(today).let { it == DueStatus.DUE || it == DueStatus.OVERDUE }
                if (!open || statement === typed.last()) add(bill)
            }
            missingStatement(card, typed, today)?.let(::add)
        }
    }

    /** The last statement, when its amount wasn't typed and it was due since the card is followed. */
    private fun missingStatement(card: BilledCard, typed: List<CardStatement>, today: LocalDate): CardBill? {
        val statementDay = card.statementDay ?: return null
        val dueDay = card.dueDay ?: return null
        val date = lastStatementOn(today, statementDay)
        // One in a month: changing the statement day doesn't ask for the same one again.
        if (typed.any { it.date >= date || YearMonth.from(it.date) == YearMonth.from(date) }) return null
        val due = dueDateOf(date, statementDay, dueDay)
        return if (due < (card.trackedFrom ?: today)) null else CardBill(card, date, due)
    }

    /** "Mark paid" on this card's bill: linked to the card, with the due date it settles. */
    fun isMarkedPayment(payment: MoneyTransaction, cardDocumentId: Long): Boolean =
        payment.documentId == cardDocumentId && payment.dueDate != null && payment.commitmentId == null &&
            payment.principalMinor == null && payment.kind != TransactionKind.INCOME

    /**
     * The statement a payment goes to. A bank takes it off the newest statement before it, so a transfer
     * to the card counts by its date. "Mark paid" also says which due it was for, as it may be dated
     * on the statement day itself; paid after the next statement, it counts for that one.
     */
    private fun statementPaidBy(payment: MoneyTransaction, card: BilledCard, typed: List<CardStatement>): CardStatement? {
        val marked = isMarkedPayment(payment, card.documentId)
        val toCard = payment.kind == TransactionKind.TRANSFER && card.accountId != null && payment.toAccountId == card.accountId
        if (!marked && !toCard) return null
        val byDate = typed.lastOrNull { it.date < payment.date }
        val due = payment.dueDate.takeIf { marked } ?: return byDate
        // The statement may have been removed since: then its due is too far from the one before it.
        val byDue = typed.lastOrNull { covers(it.date, due) }
        return listOfNotNull(byDate, byDue).maxByOrNull { it.date }
    }

    /** True if [due] can be the due date of the statement of [statementDate]: after it, within a month. */
    private fun covers(statementDate: LocalDate, due: LocalDate): Boolean =
        statementDate < due && due <= statementDate.plusMonths(1).plusDays(SHORT_MONTH_DAYS)

    /** The bill that is due on or near [due], a date worked out from the card's due day (its reminder). */
    fun billDueOn(bills: List<CardBill>, due: LocalDate): CardBill? = bills.lastOrNull { covers(it.statementDate, due) }

    /**
     * The bills of [cards] as dues, oldest first.
     * @param currencyCode Money's currency, for a bill whose amount isn't typed yet.
     */
    fun duesOf(
        cards: List<BilledCard>,
        statements: List<CardStatement>,
        payments: List<MoneyTransaction>,
        today: LocalDate,
        currencyCode: String,
    ): List<MoneyDue> = cards.flatMap { card ->
        billsOf(card, statements, payments, today).map { bill ->
            val status = bill.statusOn(today)
            MoneyDue(
                commitment = asCommitment(bill, currencyCode),
                dueDate = bill.dueDate,
                status = status,
                payment = bill.lastPayment.takeIf { status == DueStatus.PAID },
                cardBill = bill,
            )
        }
    }.sortedWith(MoneyDues.OLDEST_FIRST)

    /** A card's bill seen as a commitment, with what is left to pay as its amount. */
    private fun asCommitment(bill: CardBill, currencyCode: String): Commitment {
        val card = bill.card
        return Commitment(
            id = billId(card.documentId),
            title = card.title,
            amountMinor = bill.leftMinor,
            isVariable = bill.needsAmount,
            currencyCode = bill.statement?.currencyCode ?: currencyCode,
            anchorDate = bill.dueDate,
            personId = card.personId,
            personName = card.personName,
            documentId = card.documentId,
            documentTitle = card.title,
            categoryIconKey = ICON_KEY,
        )
    }

    /** A card's id among the bills. Below 0 like a loan's: a document is a card or a loan, never both. */
    fun billId(documentId: Long): Long = -documentId

    /** The icon of a card's bill and of the "Card bills" category. */
    const val ICON_KEY = "credit_card"

    /** A month counted from a short one ends up to 3 days early (28 Feb + 1 month = 28 Mar). */
    private const val SHORT_MONTH_DAYS = 3L
}
