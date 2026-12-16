package com.docvault.feature.money.domain

/**
 * What a prepayment or a new rate would do to a loan (section 17 part C). Pure Kotlin.
 * @property plan the schedule with it.
 * @property emiMinor the EMI from then on.
 * @property emisSaved how many EMIs fewer there are; below 0 when the loan gets longer.
 * @property interestSavedMinor how much less interest is paid in all; below 0 when it is more.
 */
data class LoanComparison(
    val plan: LoanPlan,
    val emiMinor: Long,
    val emisSaved: Int,
    val interestSavedMinor: Long,
) {
    companion object {
        /** Null when the loan would never be paid back, or [event] is after its last EMI. */
        fun of(record: LoanRecord, event: LoanEvent): LoanComparison? {
            // The newest of its day, as it will be once it is saved.
            val added = event.copy(id = Long.MAX_VALUE)
            val plan = LoanSchedule.of(record.loan, record.events + added)
            val step = plan.steps.firstOrNull { it.event.id == added.id } ?: return null
            if (plan.neverEnds) return null
            return LoanComparison(
                plan = plan,
                emiMinor = step.emiMinor,
                emisSaved = record.plan.installments.size - plan.installments.size,
                interestSavedMinor = record.plan.totalInterestMinor - plan.totalInterestMinor,
            )
        }
    }
}
