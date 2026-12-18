package com.docvault.feature.money.domain

import kotlinx.coroutines.flow.Flow
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth

/**
 * A monthly limit on an expense category (section 17 part D, Room v9).
 * @property limitMinor minor units (D6), more than 0.
 * @property currencyCode Money's currency when it was set (as D166). Only a budget in Money's
 *   currency is shown on the Money tab and checked (D229).
 * @property notifiedOn the day "budget reached" was last told, by a notification or because it was
 *   set below what was spent already. It counts for its month only (D227).
 */
data class Budget(
    val categoryId: Long,
    val limitMinor: Long,
    val currencyCode: String,
    val notifiedOn: LocalDate? = null,
    val createdAt: Instant = Instant.EPOCH,
    val categoryName: String = "",
    val categoryIconKey: String? = null,
    val categoryColorHex: String? = null,
) {
    fun notifiedIn(month: YearMonth): Boolean = notifiedOn != null && YearMonth.from(notifiedOn) == month
}

/** A budget and what its category spent in a month. */
data class BudgetProgress(val budget: Budget, val spentMinor: Long) {
    val limitMinor: Long get() = budget.limitMinor
    val isReached: Boolean get() = spentMinor >= budget.limitMinor
    val leftMinor: Long get() = (budget.limitMinor - spentMinor).coerceAtLeast(0)
    val overMinor: Long get() = (spentMinor - budget.limitMinor).coerceAtLeast(0)
    /** Spent ÷ limit; above 1 when over. */
    val fraction: Float get() = spentMinor.toFloat() / budget.limitMinor
}

/** Pure rules for budgets (D225–D232), kept out of Android so they can be unit-tested. */
object Budgets {

    /**
     * Each budget in [currencyCode] with what its category spent, from the month's expense totals
     * per category ([MoneyRepository.observeCategoryTotals]). The most used first, then by name.
     */
    fun progress(budgets: List<Budget>, totals: List<CategoryTotal>, currencyCode: String): List<BudgetProgress> {
        val spent = totals.filter { it.categoryId != null }.associate { it.categoryId to it.totalMinor }
        return budgets
            .filter { it.currencyCode == currencyCode }
            .map { BudgetProgress(it, spent[it.categoryId] ?: 0) }
            .sortedWith(compareByDescending<BudgetProgress> { it.fraction }.thenBy(String.CASE_INSENSITIVE_ORDER) { it.budget.categoryName })
    }

    /** The budgets reached in [today]'s month that haven't been told about in it yet: one notification each. */
    fun toNotify(progress: List<BudgetProgress>, today: LocalDate): List<BudgetProgress> {
        val month = YearMonth.from(today)
        return progress.filter { it.isReached && !it.budget.notifiedIn(month) }
    }

    /**
     * What a budget's [Budget.notifiedOn] becomes when its limit is set to [limitMinor] while its
     * category has spent [spentMinor] this month: already reached = told (the screen shows it), else
     * nothing, so reaching the new limit later this month notifies once more.
     */
    fun notifiedOnAfterSave(limitMinor: Long, spentMinor: Long, today: LocalDate): LocalDate? =
        today.takeIf { spentMinor >= limitMinor }
}

/** Budgets (section 17 part D). Only expense categories have one; it goes with its category. */
interface BudgetRepository {

    /** Every budget with its category's name, icon and color, in the categories' order. */
    fun observeBudgets(): Flow<List<Budget>>

    suspend fun getBudgets(): List<Budget>

    /**
     * Sets the monthly limit of an expense category, in [currencyCode] (Money's), and when "reached"
     * counts as told ([Budgets.notifiedOnAfterSave]).
     * @throws IllegalArgumentException for a limit ≤ 0, an unknown currency or a category that
     *   isn't an expense one.
     */
    suspend fun setBudget(categoryId: Long, limitMinor: Long, currencyCode: String, notifiedOn: LocalDate?)

    suspend fun removeBudget(categoryId: Long)

    suspend fun markNotified(categoryIds: Collection<Long>, day: LocalDate)
}
