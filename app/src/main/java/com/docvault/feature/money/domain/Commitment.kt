package com.docvault.feature.money.domain

import java.time.Instant
import java.time.LocalDate

/** How often a [Commitment] falls due. [months] is the step from one due to the next. */
enum class CommitmentFrequency(val months: Int) {
    MONTHLY(1),
    QUARTERLY(3),
    HALF_YEARLY(6),
    YEARLY(12),
}

/**
 * A bill or subscription that comes back (section 17 part B): electricity, rent, Netflix, a SIP.
 * Its dues are worked out from it ([MoneyDues]), never stored. Payments are always expenses.
 * Names next to the ids are filled by list reads (for display) and ignored when saving.
 *
 * @property amountMinor the amount of every due; with [isVariable] only an estimate, or null.
 * @property isVariable the amount differs each time, so a payment is never recorded by itself.
 * @property currencyCode the currency it is paid in: Money's currency when it was added (D166).
 * @property anchorDate the first due. It also sets the month of the non-monthly ones.
 * @property dueDay 1–31. Shorter months use their last day, so 31 = the last day of every month.
 * @property endDate the last day a due can fall on (a 12-month plan, a lease), or null.
 * @property documentId the policy or agreement it belongs to; recorded payments are linked to it too.
 * @property autoDebit the bank takes it by itself: the payment is recorded on the due date (D141).
 * @property remindDaysBefore null = the Settings default; 0 = only on the day.
 * @property isActive false while paused: no dues, the payments stay.
 * @property autoRecordedThrough kept by the app: dues up to this day are never recorded by
 *   themselves (again), so a payment the user deleted doesn't come back. Ignored when saving.
 * @property remindedOn kept by the app: the last day a reminder was shown (D163). Ignored when saving.
 */
data class Commitment(
    val id: Long = 0,
    val title: String,
    val amountMinor: Long?,
    val isVariable: Boolean = false,
    val currencyCode: String,
    val frequency: CommitmentFrequency = CommitmentFrequency.MONTHLY,
    val anchorDate: LocalDate,
    val dueDay: Int = anchorDate.dayOfMonth,
    val endDate: LocalDate? = null,
    val categoryId: Long? = null,
    val accountId: Long? = null,
    val personId: Long? = null,
    val documentId: Long? = null,
    val autoDebit: Boolean = false,
    val remindDaysBefore: Int? = null,
    val isActive: Boolean = true,
    val autoRecordedThrough: LocalDate? = null,
    val remindedOn: LocalDate? = null,
    val createdAt: Instant = Instant.EPOCH,
    val categoryName: String? = null,
    val categoryIconKey: String? = null,
    val categoryColorHex: String? = null,
    val accountName: String? = null,
    val personName: String? = null,
    val documentTitle: String? = null,
) {
    /** The amount of every due, or null when it varies (an estimate is never shown as the amount). */
    val fixedAmountMinor: Long? get() = amountMinor.takeIf { !isVariable }

    /** Its payments are recorded without asking. Without a fixed amount there is nothing true to record (D164). */
    val recordsItself: Boolean get() = autoDebit && !isVariable && amountMinor != null

    companion object {
        /** "Remind me before a due": the default and the choices for Settings (D165). */
        const val REMIND_DAYS_BEFORE = 3
        val REMIND_DAYS_CHOICES: List<Int> = listOf(1, 3, 5, 7)

        /** The most days before a due that one commitment can ask for. */
        const val MAX_REMIND_DAYS_BEFORE = 60
    }
}

/** A due the user chose to skip ("Skip this time", D161). */
data class SkippedDue(val commitmentId: Long, val dueDate: LocalDate)

enum class DueStatus {
    /** A transaction settles it. */
    PAID,

    /** Skipped by the user, or it passed while the bill was paused. */
    SKIPPED,

    /** To be paid, today or later. */
    DUE,

    /** To be paid, and its date has passed. */
    OVERDUE,

    /** The bank takes it and the app records it by itself. */
    AUTO_DEBIT,
}

/**
 * One due of a [commitment], or an EMI of a loan (part C): then [commitment] is the loan seen as a
 * bill, with the amount of this EMI and an id below 0 ([MoneyDues.loanBillId]), and [emi] is set.
 * A credit card's bill (part D) is the same with [cardBill]: its amount is what is left to pay, or
 * unknown until the user types it ([needsAmount]).
 * @property payment the transaction that settles it (the latest, if there are several); only when [DueStatus.PAID].
 */
data class MoneyDue(
    val commitment: Commitment,
    val dueDate: LocalDate,
    val status: DueStatus,
    val payment: MoneyTransaction? = null,
    val emi: LoanInstallment? = null,
    val cardBill: CardBill? = null,
) {
    /** The loan's document when this is an EMI, else null. */
    val loanDocumentId: Long? get() = commitment.documentId.takeIf { emi != null }

    /** The card's document when this is its bill, else null. */
    val cardDocumentId: Long? get() = cardBill?.card?.documentId

    /** A card statement that is out, and the app doesn't know its amount. */
    val needsAmount: Boolean get() = cardBill?.needsAmount == true

    /** Still waits for the user to pay it or skip it. */
    val isOpen: Boolean get() = status == DueStatus.DUE || status == DueStatus.OVERDUE

    /** Neither paid nor skipped: open, or taken by the bank later. */
    val isPending: Boolean get() = isOpen || status == DueStatus.AUTO_DEBIT

    /** The first day the app reminds about it. An auto-debit has its own notice the day before. */
    fun remindFrom(defaultDaysBefore: Int): LocalDate {
        val days = if (commitment.autoDebit) 0 else commitment.remindDaysBefore ?: defaultDaysBefore
        return dueDate.minusDays(days.toLong())
    }
}

/** The parts of the Money tab's Due list, in order (D172). */
enum class DueGroup {
    OVERDUE,

    /** Card statements that are out and whose amount isn't typed yet (part D). */
    NEW_STATEMENT,

    /** Today and the six days after it, also into the next month. */
    THIS_WEEK,
    LATER_THIS_MONTH,

    /** Next month or later, but its reminder has come: what a notification names is always listed. */
    COMING_UP,
}

/**
 * What several dues or bills add up to. Only fixed amounts in one currency are summed (D158,
 * D164): the others are counted, so the total is never presented as more than it is.
 * @property unknownCount those that vary or are in another currency.
 */
data class BillTotal(val knownMinor: Long = 0, val count: Int = 0, val unknownCount: Int = 0)
