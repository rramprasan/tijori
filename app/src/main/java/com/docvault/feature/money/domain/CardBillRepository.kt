package com.docvault.feature.money.domain

import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

/** Credit card statements and the bills worked out from them (section 17 part D, [CardBills]). */
interface CardBillRepository {

    /** The card's unbilled spending and bills on [today]; null when the document isn't a credit card. */
    fun observeCard(documentId: Long, today: LocalDate): Flow<CardMoney?>

    /** Every card's bills, also the ones whose amount isn't typed yet, oldest first. */
    fun observeDues(today: LocalDate): Flow<List<MoneyDue>>

    /** The bill of one statement, or null when there is none (anymore). */
    suspend fun getBill(documentId: Long, statementDate: LocalDate, today: LocalDate = LocalDate.now()): MoneyDue?

    /** The bill a reminder for [due] is about ([CardBills.billDueOn]), or null when Money doesn't know it. */
    suspend fun getBillDueOn(documentId: Long, due: LocalDate, today: LocalDate): CardBill?

    /** What was recorded on the card between the statement before [statementDate] and that day, in [currencyCode]. */
    suspend fun recordedSpending(documentId: Long, statementDate: LocalDate, currencyCode: String): Long

    /**
     * Saves what a statement says, in Money's currency when it is new. An amount of 0 = nothing to pay.
     * @throws IllegalArgumentException for an amount below 0, a due date that isn't after the
     *   statement, or a document that isn't a card.
     */
    suspend fun saveStatement(documentId: Long, statementDate: LocalDate, dueDate: LocalDate, amountMinor: Long)

    /** "Nothing to pay" for a statement without an amount, or "Skip this time" for one with. [reopen] is its Undo. */
    suspend fun settle(documentId: Long, statementDate: LocalDate, dueDate: LocalDate)

    suspend fun reopen(documentId: Long, statementDate: LocalDate)

    /** "Count the bill payment as spending" (D142), for payments from now on. */
    suspend fun setPaymentIsSpending(documentId: Long, on: Boolean)

    /** The app's "Card bills" expense category, made the first time it is needed. */
    suspend fun cardBillCategoryId(): Long

    /** The card's "Paid with" label, which a payment goes to; made if there is none. */
    suspend fun accountOf(documentId: Long): Long?

    /** What the card's bill was paid from last time. */
    suspend fun lastPaidFrom(documentId: Long): Long?

    /** Follows the credit cards with a statement and a due day that aren't yet, from [today] on ([BilledCard.trackedFrom]). */
    suspend fun startTracking(today: LocalDate)
}
