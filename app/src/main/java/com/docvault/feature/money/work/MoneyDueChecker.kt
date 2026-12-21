package com.docvault.feature.money.work

import android.content.Context
import com.docvault.R
import com.docvault.core.datastore.SettingsRepository
import com.docvault.core.notifications.MoneyNotification
import com.docvault.core.notifications.NotificationHelper
import com.docvault.core.util.DateFormatting
import com.docvault.core.util.Money
import com.docvault.feature.money.domain.AllDues
import com.docvault.feature.money.domain.Commitment
import com.docvault.feature.money.domain.DueStatus
import com.docvault.feature.money.domain.MoneyDue
import com.docvault.feature.security.domain.SecuritySettingsRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Instant
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The daily money check (section 17), run by the reminder worker, for bills and EMIs (a card's bill
 * has the reminder on its document, see ReminderChecker):
 * 1. record the auto-debit payments whose date has come, also those of days the phone was off;
 * 2. post one notification per auto-debit that is taken tomorrow;
 * 3. post one summary of the bills to pay;
 * 4. tell about budgets reached ([BudgetChecker], part D);
 * 5. remind about money lent or borrowed whose day has come ([DebtChecker], part D).
 *
 * While Money is off nothing happens; turning it on again catches up (D168). Recording doesn't
 * need notifications. A bill is reminded about when its "remind before" day comes and again on its
 * due date, each once ([Commitment.remindedOn], D163). The summary then lists every bill that is
 * still open, because it replaces the one before.
 */
@Singleton
class MoneyDueChecker @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val settingsRepository: SettingsRepository,
    private val allDues: AllDues,
    private val notificationHelper: NotificationHelper,
    private val securitySettings: SecuritySettingsRepository,
    private val budgetChecker: BudgetChecker,
    private val debtChecker: DebtChecker,
) {
    private val mutex = Mutex()

    /** Returns the number of notifications posted, budgets' and lend & borrow's (part D) included. */
    suspend fun check(today: LocalDate = LocalDate.now(), now: Instant = Instant.now()): Int =
        // Budgets after the dues: an auto-debit recorded just now may reach one.
        checkDues(today, now) + budgetChecker.check(today) + debtChecker.check(today)

    private suspend fun checkDues(today: LocalDate, now: Instant): Int = mutex.withLock {
        val settings = settingsRepository.settings.first()
        if (!settings.moneyEnabled) {
            notificationHelper.cancelMoney()
            return@withLock 0
        }
        allDues.catchUp(today, now)
        // Nothing is marked as reminded, so the reminders come once notifications are on.
        if (!notificationHelper.canPostReminders()) return@withLock 0

        val (debits, open) = cancelOutdated(today, settings.moneyDueDaysBefore)

        // With the app lock on, notifications show no titles and no amounts (D41).
        val hideContent = securitySettings.settings.first().lockEnabled
        val newDebits = debits.filter { due -> due.commitment.remindedOn.let { it == null || it < today } }
        val toPay = open.takeIf { dues -> dues.any { it.needsReminder(settings.moneyDueDaysBefore, today) } }.orEmpty()
        val notifications = buildList {
            if (toPay.isNotEmpty()) add(summaryNotification(toPay, today))
            newDebits.mapTo(this, ::debitNotification)
        }
        if (!notificationHelper.postMoney(notifications, hideContent)) return@withLock 0
        allDues.markReminded(newDebits + toPay, today)
        notifications.size
    }

    /**
     * Brings records and notifications in line right after a change in the app (a bill saved, paid,
     * skipped or deleted) and when the Money tab opens (D174). Records what is due, takes back
     * notices that are no longer true and updates the others without a sound. It never shows a new
     * notification: those come with the daily [check].
     */
    suspend fun refresh(today: LocalDate = LocalDate.now(), now: Instant = Instant.now()) {
        refreshDues(today, now)
        // A budget reached is news, so unlike a bill's reminder it is told right away (D226).
        budgetChecker.check(today)
        debtChecker.refresh(today)
    }

    private suspend fun refreshDues(today: LocalDate, now: Instant) = mutex.withLock {
        val settings = settingsRepository.settings.first()
        if (!settings.moneyEnabled) return@withLock
        allDues.catchUp(today, now)
        val (debits, open) = cancelOutdated(today, settings.moneyDueDaysBefore)
        val shown = buildList {
            if (open.isNotEmpty()) add(summaryNotification(open, today))
            debits.mapTo(this, ::debitNotification)
        }.filter { notificationHelper.isMoneyShown(it.id) }
        notificationHelper.postMoney(shown, hideContent = securitySettings.settings.first().lockEnabled, silent = true)
    }

    /** What can be reminded about today: auto-debits taken tomorrow and the [open] dues whose reminder has come. */
    private data class Reminders(val debits: List<MoneyDue>, val open: List<MoneyDue>)

    /** Takes back what is still shown from before and no longer true ("debits tomorrow", a paid bill). */
    private suspend fun cancelOutdated(today: LocalDate, defaultDaysBefore: Int): Reminders {
        val tomorrow = today.plusDays(1)
        val dues = allDues.getRemindable(today.plusDays(Commitment.MAX_REMIND_DAYS_BEFORE.toLong()), today)
        val debits = dues.filter { it.status == DueStatus.AUTO_DEBIT && it.dueDate == tomorrow }
        val open = dues.filter { it.isOpen && it.remindFrom(defaultDaysBefore) <= today }
        notificationHelper.cancelMoney(
            keep = debits.mapTo(HashSet()) { it.commitment.id } + if (open.isEmpty()) emptySet() else setOf(MoneyNotification.SUMMARY_ID),
        )
        return Reminders(debits, open)
    }

    /** One of its reminder days has come since the last reminder. */
    private fun MoneyDue.needsReminder(defaultDaysBefore: Int, today: LocalDate): Boolean {
        val last = commitment.remindedOn
        return listOf(remindFrom(defaultDaysBefore), dueDate).any { it <= today && (last == null || it > last) }
    }

    private fun debitNotification(due: MoneyDue): MoneyNotification {
        val amount = due.commitment.fixedAmountText()
        return MoneyNotification(
            id = due.commitment.id,
            title = due.commitment.label(),
            text = if (amount != null) {
                context.getString(R.string.money_notification_debit, amount)
            } else {
                context.getString(R.string.money_notification_debit_varies)
            },
            hiddenText = context.getString(R.string.money_notification_debit_hidden),
        )
    }

    /** "Due in 3 days" / "Electricity, Netflix · ₹1,948", or "3 bills to pay" when the days differ. */
    private fun summaryNotification(open: List<MoneyDue>, today: LocalDate): MoneyNotification {
        val sameDay = open.distinctBy { it.dueDate }.size == 1
        val names = open.map { it.commitment.label() }.distinct().joinToString(", ")
        // A total only when it is the whole truth: every amount fixed, in one currency.
        val total = if (open.all { it.commitment.fixedAmountText() != null } && open.distinctBy { it.commitment.currencyCode }.size == 1) {
            Money.format(open.sumOf { it.commitment.amountMinor ?: 0 }, open.first().commitment.currencyCode, dropZeroFraction = true)
        } else {
            context.getString(R.string.money_notification_varies).takeIf { open.size == 1 }
        }
        return MoneyNotification(
            id = MoneyNotification.SUMMARY_ID,
            title = if (sameDay) {
                dueText(open.first().dueDate, today)
            } else {
                context.resources.getQuantityString(R.plurals.money_notification_summary, open.size, open.size)
            },
            text = listOfNotNull(names, total).joinToString(SEPARATOR),
            lines = if (open.size == 1) {
                emptyList()
            } else {
                open.map { due ->
                    listOfNotNull(
                        due.commitment.label(),
                        dueText(due.dueDate, today).takeUnless { sameDay },
                        due.commitment.fixedAmountText() ?: context.getString(R.string.money_notification_varies),
                    ).joinToString(SEPARATOR)
                }
            },
            hiddenText = context.getString(R.string.money_notification_due_hidden),
        )
    }

    private fun dueText(date: LocalDate, today: LocalDate): String {
        val days = ChronoUnit.DAYS.between(today, date).toInt()
        return when {
            days == 0 -> context.getString(R.string.money_due_today)
            days == 1 -> context.getString(R.string.money_due_tomorrow)
            days > 1 -> context.resources.getQuantityString(R.plurals.money_due_in, days, days)
            else -> context.getString(R.string.money_was_due, DateFormatting.format(date))
        }
    }

    /** "School fees · Riya" (section 14), or just the title. */
    private fun Commitment.label(): String =
        personName?.let { context.getString(R.string.notification_title_with_person, title, it) } ?: title

    private fun Commitment.fixedAmountText(): String? =
        fixedAmountMinor?.let { Money.format(it, currencyCode, dropZeroFraction = true) }

    private companion object {
        const val SEPARATOR = " · "
    }
}
