package com.docvault.feature.money.domain

import kotlinx.coroutines.flow.Flow
import java.time.Instant
import java.time.LocalDate

/** Which way the money went: lent to someone (they owe you) or borrowed from them (you owe them). */
enum class DebtDirection { LENT, BORROWED }

/**
 * Money lent to or borrowed from someone (section 17 part D, Room v10): "Lent ₹5,000 to Ravi".
 * It isn't an income or an expense, so it never counts in In, Out, reports or budgets (D233).
 * @property name free text, not a family member: who it was lent to or borrowed from.
 * @property amountMinor what was lent or borrowed, minor units (D6), more than 0.
 * @property repaidMinor what came back (or was paid back) so far, 0 up to [amountMinor] (D234).
 * @property currencyCode Money's currency when it was saved (as D166).
 * @property date the day it was lent or borrowed.
 * @property remindOn the day to be reminded about it, if any (D235).
 * @property remindedOn the day it was last reminded about; a reminder comes once for each [remindOn].
 * @property settledOn the day it was settled: all of it came back, or it was closed with "Settle".
 */
data class Debt(
    val id: Long = 0,
    val direction: DebtDirection,
    val name: String,
    val amountMinor: Long,
    val repaidMinor: Long = 0,
    val currencyCode: String,
    val date: LocalDate,
    val remindOn: LocalDate? = null,
    val remindedOn: LocalDate? = null,
    val note: String? = null,
    val settledOn: LocalDate? = null,
    val createdAt: Instant = Instant.EPOCH,
    val updatedAt: Instant = Instant.EPOCH,
) {
    val isSettled: Boolean get() = settledOn != null

    /** What is still owed, never below 0. */
    val leftMinor: Long get() = (amountMinor - repaidMinor).coerceAtLeast(0)

    /** Open, and its remind day has come: it needs a word with [name]. */
    fun isDue(today: LocalDate): Boolean = !isSettled && remindOn != null && remindOn <= today

    /** Its remind day has come and it hasn't been reminded about for that day yet. */
    fun needsReminder(today: LocalDate): Boolean =
        isDue(today) && remindOn != null && (remindedOn == null || remindedOn < remindOn)
}

/**
 * What the open debts add up to in Money's currency (D237).
 * @property otherCurrencyCount open debts in another currency, not counted.
 */
data class DebtTotals(
    val owedToYouMinor: Long = 0,
    val owedToYouCount: Int = 0,
    val youOweMinor: Long = 0,
    val youOweCount: Int = 0,
    val otherCurrencyCount: Int = 0,
) {
    val isEmpty: Boolean get() = owedToYouCount == 0 && youOweCount == 0
}

/** Pure rules for lend & borrow (D233–D239), kept out of Android so they can be unit-tested. */
object Debts {

    fun totals(debts: List<Debt>, currencyCode: String): DebtTotals {
        val open = debts.filter { !it.isSettled }
        val counted = open.filter { it.currencyCode == currencyCode }
        val lent = counted.filter { it.direction == DebtDirection.LENT }
        val borrowed = counted.filter { it.direction == DebtDirection.BORROWED }
        return DebtTotals(
            owedToYouMinor = lent.sumOf { it.leftMinor },
            owedToYouCount = lent.size,
            youOweMinor = borrowed.sumOf { it.leftMinor },
            youOweCount = borrowed.size,
            otherCurrencyCount = open.size - counted.size,
        )
    }

    /**
     * The open ones of one [direction] as the list shows them: those whose remind day has come
     * first (the earliest day first), then the newest.
     */
    fun open(debts: List<Debt>, direction: DebtDirection, today: LocalDate): List<Debt> =
        debts.filter { !it.isSettled && it.direction == direction }
            .sortedWith(
                compareByDescending<Debt> { it.isDue(today) }
                    .thenBy { if (it.isDue(today)) it.remindOn else null }
                    .thenByDescending { it.date }
                    .thenByDescending { it.id },
            )

    /** The settled ones, the latest settled first. */
    fun settled(debts: List<Debt>): List<Debt> =
        debts.filter { it.isSettled }.sortedWith(compareByDescending<Debt> { it.settledOn }.thenByDescending { it.id })

    /** The open ones whose remind day has come, the earliest first: the Money tab lists them (D236). */
    fun due(debts: List<Debt>, today: LocalDate): List<Debt> =
        debts.filter { it.isDue(today) }.sortedWith(compareBy<Debt> { it.remindOn }.thenBy { it.id })

    /**
     * [debt] after [amountMinor] more came back on [today]. Reaching the whole amount settles it.
     * @throws IllegalArgumentException for an amount ≤ 0 or more than what is left.
     */
    fun repay(debt: Debt, amountMinor: Long, today: LocalDate): Debt {
        require(amountMinor > 0) { "A repayment must be more than 0" }
        require(amountMinor <= debt.leftMinor) { "More than what is left" }
        val repaid = debt.repaidMinor + amountMinor
        return debt.copy(repaidMinor = repaid, settledOn = if (repaid >= debt.amountMinor) today else debt.settledOn)
    }

    /** "Settle": closed on [today] with what came back so far; what is left isn't owed any more (D234). */
    fun settle(debt: Debt, today: LocalDate): Debt = if (debt.isSettled) debt else debt.copy(settledOn = today)

    /** Open again, with the amounts as they are. One paid in full can't be reopened ([canReopen]). */
    fun reopen(debt: Debt): Debt = if (canReopen(debt)) debt.copy(settledOn = null) else debt

    /** Only one closed with something still left: one paid in full has nothing to wait for. */
    fun canReopen(debt: Debt): Boolean = debt.isSettled && debt.leftMinor > 0

    /**
     * [edited] as it is saved over [stored] (null = a new one) on [today]: a new or moved remind
     * day reminds again; paid in full settles it, and no longer paid in full opens a debt that was
     * settled that way.
     */
    fun saved(stored: Debt?, edited: Debt, today: LocalDate): Debt {
        val remindedOn = if (stored != null && stored.remindOn == edited.remindOn) stored.remindedOn else null
        val settledOn = when {
            edited.repaidMinor >= edited.amountMinor -> stored?.settledOn ?: today
            // It was closed with "Settle" while something was left: it stays closed.
            stored != null && stored.isSettled && stored.repaidMinor < stored.amountMinor -> stored.settledOn
            else -> null
        }
        return edited.copy(remindedOn = remindedOn, settledOn = settledOn)
    }
}

/** Lend & borrow (section 17 part D). */
interface DebtRepository {

    fun observeDebts(): Flow<List<Debt>>

    suspend fun getDebts(): List<Debt>

    suspend fun getDebt(id: Long): Debt?

    /**
     * Adds ([Debt.id] 0) or updates a debt, as it is: [Debts.saved] has the rules. Also puts back a
     * deleted one with its id (Undo). Returns its id.
     * @throws IllegalArgumentException for an empty name, an amount ≤ 0, a repaid amount below 0 or
     *   above the amount, or an unknown currency.
     */
    suspend fun saveDebt(debt: Debt): Long

    suspend fun deleteDebt(id: Long)

    suspend fun markReminded(ids: Collection<Long>, day: LocalDate)
}
