package com.docvault.feature.money.domain

import java.time.Instant
import java.time.LocalDate

enum class LoanType {
    HOME,
    VEHICLE,
    PERSONAL,
    EDUCATION,
    GOLD,

    /** A purchase paid in EMIs, often at 0 % ("no-cost EMI"). */
    CONSUMER,
    OTHER,
}

/**
 * A loan paid back in monthly EMIs (section 17 part C): the details of a document in the "Loans"
 * category, as cards are. The lender, the loan number and the person stay on the document. What is
 * still owed is worked out ([LoanSchedule]), never stored.
 *
 * @property currencyCode the currency it is paid in: Money's currency when it was added (D166).
 * @property annualRateBps the yearly rate in hundredths of a percent: 875 = 8.75 %. 0 for no-cost
 *   EMIs. Later rates are [LoanEvent]s.
 * @property firstEmiDate always the [dueDay] of its month.
 * @property dueDay 1–31. Shorter months use their last day, so 31 = the last day of every month.
 * @property emiMinor worked out ([LoanSchedule.emi]) or the bank's own figure.
 * @property accountId paid with.
 * @property autoDebit the bank takes it by itself: the payment is recorded on the due date (D141).
 * @property trackedFrom EMIs due before this day were paid before the loan was added here. They
 *   count as paid and are never asked for or recorded.
 * @property closedOn the day the loan was foreclosed or marked finished; no EMIs after it.
 * @property remindDaysBefore null = the Settings default, as for [Commitment].
 * @property autoRecordedThrough kept by the app, as for [Commitment]. Ignored when saving.
 * @property remindedOn kept by the app, as for [Commitment]. Ignored when saving.
 */
data class Loan(
    val documentId: Long,
    val loanType: LoanType,
    val principalMinor: Long,
    val currencyCode: String,
    val annualRateBps: Int,
    val tenureMonths: Int,
    val firstEmiDate: LocalDate,
    val dueDay: Int = firstEmiDate.dayOfMonth,
    val emiMinor: Long,
    val accountId: Long? = null,
    val autoDebit: Boolean = true,
    val trackedFrom: LocalDate = firstEmiDate,
    val closedOn: LocalDate? = null,
    val remindDaysBefore: Int? = null,
    val autoRecordedThrough: LocalDate? = null,
    val remindedOn: LocalDate? = null,
) {
    companion object {
        /** 50 years. */
        const val MAX_TENURE_MONTHS = 600

        /** 100 % a year. */
        const val MAX_RATE_BPS = 10_000
    }
}

enum class LoanEventKind { PREPAYMENT, RATE_CHANGE }

/** What a prepayment or a new rate changes: how long the loan runs, or the EMI. */
enum class PrepayMode {
    /** The EMI stays and the number of EMIs follows. */
    REDUCE_TENURE,

    /** The number of EMIs stays and the EMI follows. */
    REDUCE_EMI,
}

/**
 * Something that changed a loan's schedule on [date]. An EMI due on that day comes first.
 *
 * @property amountMinor prepayments only.
 * @property newRateBps rate changes only: the rate from [date] on.
 * @property mode a higher rate with [PrepayMode.REDUCE_TENURE] makes the loan longer.
 * @property newEmiMinor the EMI from then on when the bank names one; null = worked out from [mode].
 * @property createdAt tells two events apart when backups are merged.
 */
data class LoanEvent(
    val id: Long = 0,
    val loanDocumentId: Long,
    val date: LocalDate,
    val kind: LoanEventKind,
    val amountMinor: Long? = null,
    val newRateBps: Int? = null,
    val mode: PrepayMode = PrepayMode.REDUCE_TENURE,
    val newEmiMinor: Long? = null,
    val createdAt: Instant = Instant.EPOCH,
)

/**
 * A loan with everything that happened to it, and its schedule. The rest comes from the rows it
 * points at: its document's title, lender and person, and the "Paid with" label.
 * @property cardDocumentId the saved card its EMIs are charged to ("no-cost EMI"), or null.
 * @property categoryId the app's own EMI category, for its entries.
 */
data class LoanRecord(
    val loan: Loan,
    val events: List<LoanEvent>,
    val title: String = "",
    val lender: String? = null,
    val personId: Long? = null,
    val personName: String? = null,
    val accountName: String? = null,
    val cardDocumentId: Long? = null,
    val categoryId: Long? = null,
    val categoryName: String? = null,
    val categoryIconKey: String? = null,
    val categoryColorHex: String? = null,
) {
    val plan: LoanPlan by lazy { LoanSchedule.of(loan, events) }

    /** Closed, or its last EMI is before [today]. */
    fun isOver(today: LocalDate): Boolean =
        (loan.closedOn != null && loan.closedOn <= today) || (!plan.neverEnds && plan.installments.none { it.dueDate >= today })

    /** The EMI from [today] on; null when there is none left. */
    fun emiFrom(today: LocalDate): Long? = if (isOver(today)) null else plan.installments.firstOrNull { it.dueDate >= today }?.amountMinor
}
