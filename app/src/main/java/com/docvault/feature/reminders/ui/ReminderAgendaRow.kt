package com.docvault.feature.reminders.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxDefaults
import androidx.compose.material3.SwipeToDismissBoxState
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.docvault.R
import com.docvault.core.designsystem.Dimens
import com.docvault.core.designsystem.PreviewSurface
import com.docvault.core.designsystem.ThemePreviews
import com.docvault.core.designsystem.component.FadingText
import com.docvault.core.designsystem.numeralMedium
import com.docvault.core.designsystem.urgencyColors
import com.docvault.core.util.DateFormatting
import com.docvault.feature.documents.domain.ExpiryUrgency
import com.docvault.feature.reminders.domain.Reminder
import com.docvault.feature.reminders.domain.ReminderRepeat
import com.docvault.feature.reminders.domain.ReminderType
import com.docvault.feature.reminders.domain.UpcomingReminder
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

/** Width of the date column, the same as Home's "Expiring soon" rows. */
private val DateColumnWidth = 48.dp

/**
 * One reminder on the Reminders tab's agenda (section 16, Ledger), built like Home's dated rows: the
 * day it rings (day over short month), the document, then what is due and which reminder this is
 * ("Expires 23 Dec 2026 · 9 days before"), and a switch. Off or sent reminders go quiet; an overdue
 * one has its date in the urgent color and says "Due now". Swiping it away (end to start) deletes it
 * — the snackbar offers Undo — and TalkBack offers the same as a "Delete" action. Tapping the row
 * opens the document.
 */
@Composable
fun AgendaRow(
    item: UpcomingReminder,
    today: LocalDate,
    onToggle: (Boolean) -> Unit,
    onDelete: () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    personName: String? = null,
    divider: Boolean = false,
) {
    val reminder = item.reminder
    // Plain remember, not saveable: after Undo the row comes back under the same list key, and a
    // restored "dismissed" state would delete it again at once.
    val threshold = SwipeToDismissBoxDefaults.positionalThreshold
    val dismissState = remember { SwipeToDismissBoxState(SwipeToDismissBoxValue.Settled, threshold) }
    LaunchedEffect(dismissState.currentValue) {
        if (dismissState.currentValue == SwipeToDismissBoxValue.EndToStart) onDelete()
    }
    val deleteLabel = stringResource(R.string.reminder_delete, reminderTitle(reminder))
    SwipeToDismissBox(
        state = dismissState,
        enableDismissFromStartToEnd = false,
        backgroundContent = { DeleteBackground() },
        modifier = modifier.semantics {
            customActions = listOf(
                CustomAccessibilityAction(deleteLabel) {
                    onDelete()
                    true
                },
            )
        },
    ) {
        AgendaRowContent(
            item = item,
            today = today,
            onToggle = onToggle,
            onClick = onClick,
            personName = personName,
            divider = divider,
        )
    }
}

/** Behind a row being swiped away: the expired red with a delete icon at the end. */
@Composable
private fun DeleteBackground() {
    val colors = urgencyColors(ExpiryUrgency.EXPIRED)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.container)
            .padding(horizontal = Dimens.screenPadding + Dimens.space4),
        contentAlignment = Alignment.CenterEnd,
    ) {
        Icon(Icons.Outlined.Delete, contentDescription = null, tint = colors.content)
    }
}

@Composable
private fun AgendaRowContent(
    item: UpcomingReminder,
    today: LocalDate,
    onToggle: (Boolean) -> Unit,
    onClick: () -> Unit,
    personName: String?,
    divider: Boolean,
) {
    val reminder = item.reminder
    val date = reminder.triggerDate
    val quiet = !reminder.isEnabled || reminder.isFinished()
    val overdue = reminder.isDue(today) && date < today
    val haptics = LocalHapticFeedback.current
    val toggleLabel = stringResource(R.string.reminder_toggle, reminderTitle(reminder))
    val locale = Locale.getDefault()
    val month = remember(date, today) {
        val short = date.month.getDisplayName(TextStyle.SHORT, locale).uppercase(locale)
        if (date.year == today.year) short else "$short ’${date.year % 100}"
    }
    val variant = MaterialTheme.colorScheme.onSurfaceVariant
    val dayColor = when {
        overdue -> urgencyColors(ExpiryUrgency.WITHIN_7_DAYS).accent
        quiet -> variant
        else -> MaterialTheme.colorScheme.onSurface
    }
    // The row covers the delete background while it rests.
    Column(Modifier.background(MaterialTheme.colorScheme.surface)) {
        if (divider) {
            HorizontalDivider(
                thickness = Dimens.hairline,
                color = MaterialTheme.colorScheme.outlineVariant,
                modifier = Modifier.padding(horizontal = Dimens.screenPadding),
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .heightIn(min = 64.dp)
                .padding(start = Dimens.screenPadding, end = Dimens.space8, top = Dimens.space8, bottom = Dimens.space8),
            horizontalArrangement = Arrangement.spacedBy(Dimens.space12),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier
                    .width(DateColumnWidth)
                    .clearAndSetSemantics { contentDescription = DateFormatting.format(date) },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = date.dayOfMonth.toString(),
                    style = MaterialTheme.typography.numeralMedium.copy(fontSize = 22.sp, lineHeight = 24.sp),
                    color = dayColor,
                    maxLines = 1,
                )
                Text(
                    text = month,
                    style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.sp),
                    color = variant,
                    maxLines = 1,
                )
            }
            Column(Modifier.weight(1f)) {
                Text(
                    text = item.documentTitle,
                    style = MaterialTheme.typography.titleSmall,
                    color = if (quiet) variant else MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                // Turning the switch changes this line ("Off"); it cross-fades (section 11 E).
                FadingText(
                    text = agendaMeta(item, today, personName),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (overdue) dayColor else variant,
                )
            }
            Switch(
                checked = reminder.isEnabled,
                onCheckedChange = { on ->
                    haptics.performHapticFeedback(if (on) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff)
                    onToggle(on)
                },
                modifier = Modifier
                    .padding(end = Dimens.space8)
                    .semantics { contentDescription = toggleLabel },
            )
        }
    }
}

/**
 * What is due and which reminder this is: "Asha · Expires 23 Dec 2026 · 9 days before",
 * "Bill due on 18 Dec · Every month", "Renew the policy · Every year · Off", "Your reminder · Due now".
 */
@Composable
private fun agendaMeta(item: UpcomingReminder, today: LocalDate, personName: String?): String {
    val reminder = item.reminder
    val parts = buildList {
        personName?.let(::add)
        when (reminder.type) {
            ReminderType.EXPIRY -> {
                item.documentExpiryDate?.let { add(stringResource(R.string.expiry_on_date, DateFormatting.format(it))) }
                add(reminderTitle(reminder))
            }
            ReminderType.CARD_BILL -> add(reminderTitle(reminder))
            ReminderType.CUSTOM -> add(reminder.message ?: stringResource(R.string.reminder_custom_meta))
        }
        repeatLabel(reminder.repeat)?.let(::add)
        when {
            !reminder.isEnabled -> add(stringResource(R.string.reminder_status_off))
            reminder.isFinished() -> add(stringResource(R.string.reminder_status_sent))
            reminder.isDue(today) -> add(stringResource(R.string.reminder_due_now))
        }
    }
    return parts.joinToString(" · ")
}

@ThemePreviews
@Composable
private fun AgendaRowPreview() {
    val today = LocalDate.of(2026, 12, 8)
    PreviewSurface {
        Column {
            AgendaRow(
                item = UpcomingReminder(
                    reminder = Reminder(id = 1, documentId = 1, type = ReminderType.EXPIRY, offsetDays = 9, triggerDate = today.plusDays(6)),
                    documentTitle = "Health policy",
                    documentExpiryDate = today.plusDays(15),
                ),
                today = today,
                onToggle = {},
                onDelete = {},
                onClick = {},
            )
            AgendaRow(
                item = UpcomingReminder(
                    reminder = Reminder(id = 2, documentId = 2, type = ReminderType.EXPIRY, offsetDays = 7, triggerDate = today.minusDays(1)),
                    documentTitle = "Bike insurance",
                    documentExpiryDate = today.plusDays(6),
                ),
                today = today,
                onToggle = {},
                onDelete = {},
                onClick = {},
                divider = true,
            )
            AgendaRow(
                item = UpcomingReminder(
                    reminder = Reminder(
                        id = 3,
                        documentId = 3,
                        type = ReminderType.CUSTOM,
                        triggerDate = today.plusDays(30),
                        message = "Renew the policy",
                        repeat = ReminderRepeat.YEARLY,
                        isEnabled = false,
                    ),
                    documentTitle = "Car insurance 2026",
                    documentExpiryDate = null,
                ),
                today = today,
                onToggle = {},
                onDelete = {},
                onClick = {},
                divider = true,
            )
        }
    }
}
