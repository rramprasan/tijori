package com.docvault.feature.money.work

import android.content.Context
import com.docvault.R
import com.docvault.core.datastore.SettingsRepository
import com.docvault.core.notifications.MoneyNotification
import com.docvault.core.notifications.NotificationHelper
import com.docvault.core.util.DateFormatting
import com.docvault.core.util.Money
import com.docvault.feature.money.domain.Debt
import com.docvault.feature.money.domain.DebtDirection
import com.docvault.feature.money.domain.DebtRepository
import com.docvault.feature.security.domain.SecuritySettingsRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Lend & borrow reminders (section 17 part D, D235): one notification for each open debt whose
 * "remind on" day has come, once for that day ([Debt.remindedOn]). The daily money check posts
 * them, also those of days the phone was off, like a bill's reminder (D174). Changes in the app
 * ([refresh]) take back those that are no longer true (settled, deleted, the day moved on) and
 * update the others without a sound. While Money is off it only takes them back.
 */
@Singleton
class DebtChecker @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val settingsRepository: SettingsRepository,
    private val debtRepository: DebtRepository,
    private val notificationHelper: NotificationHelper,
    private val securitySettings: SecuritySettingsRepository,
) {
    private val mutex = Mutex()

    /** The daily check. Returns the number of notifications posted. */
    suspend fun check(today: LocalDate = LocalDate.now()): Int = mutex.withLock {
        val due = cancelOutdated(today) ?: return@withLock 0
        // Nothing is marked as reminded, so the reminders come once notifications are on (as D168).
        if (!notificationHelper.canPostReminders()) return@withLock 0
        val toRemind = due.filter { it.needsReminder(today) }
        if (toRemind.isEmpty()) return@withLock 0
        // With the app lock on, notifications show no names and no amounts (D41).
        val hideContent = securitySettings.settings.first().lockEnabled
        if (!notificationHelper.postDebts(toRemind.map(::notification), hideContent)) return@withLock 0
        debtRepository.markReminded(toRemind.map { it.id }, today)
        toRemind.size
    }

    /** After a change in the app: takes back what is no longer true and updates the rest silently. Never posts a new one. */
    suspend fun refresh(today: LocalDate = LocalDate.now()) = mutex.withLock {
        val due = cancelOutdated(today) ?: return@withLock
        val shown = notificationHelper.shownDebts()
        val update = due.filter { it.id in shown }
        if (update.isNotEmpty()) {
            notificationHelper.postDebts(update.map(::notification), securitySettings.settings.first().lockEnabled, silent = true)
        }
    }

    /** Takes back the reminders of debts that aren't due any more. Null while Money is off (all taken back). */
    private suspend fun cancelOutdated(today: LocalDate): List<Debt>? {
        if (!settingsRepository.settings.first().moneyEnabled) {
            notificationHelper.cancelDebts()
            return null
        }
        val due = debtRepository.getDebts().filter { it.isDue(today) }
        notificationHelper.cancelDebts(keep = due.mapTo(HashSet()) { it.id })
        return due
    }

    /** "Ravi owes you ₹3,000" / "Lent on 3 Dec 2026 · for the trip", or "You owe Priya ₹2,000". */
    private fun notification(debt: Debt): MoneyNotification {
        val left = Money.format(debt.leftMinor, debt.currencyCode, dropZeroFraction = true)
        val date = DateFormatting.format(debt.date)
        val (title, text) = when (debt.direction) {
            DebtDirection.LENT -> context.getString(R.string.debt_notification_lent_title, debt.name, left) to
                context.getString(R.string.debt_notification_lent_text, date)
            DebtDirection.BORROWED -> context.getString(R.string.debt_notification_borrowed_title, debt.name, left) to
                context.getString(R.string.debt_notification_borrowed_text, date)
        }
        return MoneyNotification(
            id = debt.id,
            title = title,
            text = listOfNotNull(text, debt.note).joinToString(" · "),
            hiddenText = context.getString(R.string.debt_notification_hidden),
        )
    }
}
