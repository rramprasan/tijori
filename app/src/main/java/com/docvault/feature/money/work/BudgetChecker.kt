package com.docvault.feature.money.work

import android.content.Context
import com.docvault.R
import com.docvault.core.datastore.SettingsRepository
import com.docvault.core.notifications.MoneyNotification
import com.docvault.core.notifications.NotificationHelper
import com.docvault.core.util.Money
import com.docvault.feature.money.domain.BudgetProgress
import com.docvault.feature.money.domain.BudgetRepository
import com.docvault.feature.money.domain.Budgets
import com.docvault.feature.money.domain.MoneyRepository
import com.docvault.feature.security.domain.SecuritySettingsRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate
import java.time.YearMonth
import javax.inject.Inject
import javax.inject.Singleton

/**
 * "Budget reached" (section 17 part D): one notification for each budget whose category has spent
 * its limit this month, once a month (D226, D227). Runs with the daily money check, when the Money
 * tab opens, and right after an entry or a budget is saved, so the notification comes when the
 * entry that reaches the limit is recorded. Notifications that are no longer true (an entry deleted,
 * a higher limit, a new month) are taken back. While Money is off it only takes them back (D168).
 */
@Singleton
class BudgetChecker @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val settingsRepository: SettingsRepository,
    private val budgetRepository: BudgetRepository,
    private val moneyRepository: MoneyRepository,
    private val notificationHelper: NotificationHelper,
    private val securitySettings: SecuritySettingsRepository,
) {
    private val mutex = Mutex()

    /** Returns the number of notifications posted. */
    suspend fun check(today: LocalDate = LocalDate.now()): Int = mutex.withLock {
        val settings = settingsRepository.settings.first()
        if (!settings.moneyEnabled) {
            notificationHelper.cancelBudgets()
            return@withLock 0
        }
        val currency = settings.defaultCurrency ?: Money.deviceCurrencyCode()
        val totals = moneyRepository.observeCategoryTotals(YearMonth.from(today), currency).first()
        val progress = Budgets.progress(budgetRepository.getBudgets(), totals, currency)
        notificationHelper.cancelBudgets(keep = progress.filter { it.isReached }.mapTo(HashSet()) { it.budget.categoryId })
        // Nothing is marked as told, so the notification comes once notifications are on (as D168).
        if (!notificationHelper.canPostReminders()) return@withLock 0
        val reached = Budgets.toNotify(progress, today)
        if (reached.isEmpty()) return@withLock 0
        // With the app lock on, notifications show no names and no amounts (D41).
        val hideContent = securitySettings.settings.first().lockEnabled
        if (!notificationHelper.postBudgets(reached.map(::notification), hideContent)) return@withLock 0
        budgetRepository.markNotified(reached.map { it.budget.categoryId }, today)
        reached.size
    }

    /** "Food & dining: budget reached" / "₹8,150 spent of ₹8,000 this month". */
    private fun notification(progress: BudgetProgress): MoneyNotification {
        val currency = progress.budget.currencyCode
        return MoneyNotification(
            id = progress.budget.categoryId,
            title = context.getString(R.string.budget_notification_title, progress.budget.categoryName),
            text = context.getString(
                R.string.budget_notification_text,
                Money.format(progress.spentMinor, currency, dropZeroFraction = true),
                Money.format(progress.limitMinor, currency, dropZeroFraction = true),
            ),
            hiddenText = context.getString(R.string.budget_notification_hidden),
        )
    }
}
