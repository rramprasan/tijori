package com.docvault.feature.reminders.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.docvault.R
import com.docvault.core.util.DateFormatting
import com.docvault.feature.reminders.domain.Reminder
import com.docvault.feature.reminders.domain.ReminderRepeat
import com.docvault.feature.reminders.domain.ReminderType
import java.time.LocalDate
import java.util.Locale

/** "30 days before" / "On the day" / "The day after" / the custom message / "Bill due on 18 Dec". */
@Composable
fun reminderTitle(reminder: Reminder): String = when (reminder.type) {
    ReminderType.EXPIRY -> when (val days = reminder.offsetDays) {
        null -> stringResource(R.string.reminder_expiry)
        0 -> stringResource(R.string.reminder_on_the_day)
        -1 -> stringResource(R.string.reminder_day_after)
        else -> if (days > 0) {
            pluralStringResource(R.plurals.reminder_days_before, days, days)
        } else {
            pluralStringResource(R.plurals.reminder_days_after, -days, -days)
        }
    }
    ReminderType.CUSTOM -> reminder.message ?: stringResource(R.string.reminder_custom)
    // Section 13: the due date this reminder is for, "Bill due on 18 Dec".
    ReminderType.CARD_BILL -> stringResource(R.string.reminder_card_bill, DateFormatting.format(reminder.billDueDate))
}

/** "12 Dec 2026 · Every year · Off" / "Due now" / "1 Dec 2026 · Sent". */
@Composable
fun reminderSchedule(reminder: Reminder, today: LocalDate): String {
    val parts = buildList {
        add(
            when {
                reminder.isDue(today) -> stringResource(R.string.reminder_due_now)
                reminder.triggerDate == today -> stringResource(R.string.reminder_today)
                reminder.triggerDate == today.plusDays(1) -> stringResource(R.string.reminder_tomorrow)
                else -> DateFormatting.format(reminder.triggerDate)
            },
        )
        repeatLabel(reminder.repeat)?.let(::add)
        when {
            !reminder.isEnabled -> add(stringResource(R.string.reminder_status_off))
            reminder.isFinished() -> add(stringResource(R.string.reminder_status_sent))
        }
    }
    return parts.joinToString(" · ")
}

@Composable
fun repeatLabel(repeat: ReminderRepeat): String? = when (repeat) {
    ReminderRepeat.NONE -> null
    ReminderRepeat.MONTHLY -> stringResource(R.string.reminder_repeat_monthly)
    ReminderRepeat.YEARLY -> stringResource(R.string.reminder_repeat_yearly)
}

/**
 * One line for a document's automatic reminders: "30, 7, 1 days before · on the day · the day after".
 * [offsets] are EXPIRY offset days (D30: positive = before, 0 = on the day, negative = after).
 */
@Composable
fun automaticRemindersSummary(offsets: Collection<Int>): String {
    val distinct = offsets.distinct()
    val before = distinct.filter { it > 0 }.sortedDescending()
    val after = distinct.filter { it < -1 }.map { -it }.sorted()
    val parts = buildList {
        if (before.isNotEmpty()) add(daysList(R.plurals.reminder_summary_days_before, before))
        if (0 in distinct) add(stringResource(R.string.reminder_summary_on_the_day))
        if (-1 in distinct) add(stringResource(R.string.reminder_summary_day_after))
        if (after.isNotEmpty()) add(daysList(R.plurals.reminder_summary_days_after, after))
    }
    val locale = Locale.getDefault()
    return parts.joinToString(" · ").replaceFirstChar { it.titlecase(locale) }
}

/** "30, 7, 1 days before"; a single 1 reads "1 day before". */
@Composable
private fun daysList(pluralRes: Int, days: List<Int>): String =
    pluralStringResource(pluralRes, if (days.size == 1) days.first() else days.size, days.joinToString(", "))
