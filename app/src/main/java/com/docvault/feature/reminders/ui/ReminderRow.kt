package com.docvault.feature.reminders.ui

import androidx.compose.runtime.getValue
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.animation.animateColorAsState
import com.docvault.core.designsystem.LocalReducedMotion
import com.docvault.core.designsystem.Motion
import com.docvault.core.designsystem.component.FadingText
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.docvault.R
import com.docvault.core.designsystem.Dimens
import com.docvault.core.designsystem.PreviewSurface
import com.docvault.core.designsystem.ThemePreviews
import com.docvault.core.designsystem.tabularNumbers
import com.docvault.feature.reminders.domain.Reminder
import com.docvault.feature.reminders.domain.ReminderRepeat
import com.docvault.feature.reminders.domain.ReminderType
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

/**
 * One reminder with a leading date tile (day over short month), an on/off switch and a delete button.
 * @param documentTitle shown as the headline on the Reminders tab; null on the document's own page.
 * @param personName the document's family member (section 14): first in the supporting line.
 * @param onClick opens the document (tab) or edits a custom reminder (detail); null = not clickable.
 */
@Composable
fun ReminderRow(
    reminder: Reminder,
    today: LocalDate,
    onToggle: (Boolean) -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
    documentTitle: String? = null,
    personName: String? = null,
    onClick: (() -> Unit)? = null,
) {
    val title = reminderTitle(reminder)
    val schedule = reminderSchedule(reminder, today)
    val dimmed = !reminder.isEnabled || reminder.isFinished()
    val toggleLabel = stringResource(R.string.reminder_toggle, title)
    val haptics = LocalHapticFeedback.current
    ListItem(
        modifier = if (onClick != null) modifier.clickable(onClick = onClick) else modifier,
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        leadingContent = { ReminderDateTile(reminder.triggerDate, dimmed = dimmed) },
        headlineContent = {
            Text(documentTitle ?: title, maxLines = 2, overflow = TextOverflow.Ellipsis)
        },
        // Turning the switch changes this line ("Off"); it cross-fades (section 11 E).
        supportingContent = {
            val line = if (documentTitle != null) "$title · $schedule" else schedule
            FadingText(if (personName != null) stringResource(R.string.person_with_text, personName, line) else line)
        },
        trailingContent = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Switch(
                    checked = reminder.isEnabled,
                    onCheckedChange = { on ->
                        haptics.performHapticFeedback(if (on) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff)
                        onToggle(on)
                    },
                    modifier = Modifier.semantics { contentDescription = toggleLabel },
                )
                IconButton(
                    onClick = onDelete,
                ) {
                    Icon(Icons.Outlined.Delete, contentDescription = stringResource(R.string.reminder_delete, title))
                }
            }
        },
    )
}

/** Size of the leading tile of reminder rows (date tile, automatic-reminders icon tile). */
internal val ReminderTileSize = 48.dp

/**
 * Calendar-style tile: day number over the short month, on `secondaryContainer` (quieter when the
 * reminder is off or done). Decorative for TalkBack: the row's text already says the date.
 * Grows with large text instead of clipping.
 */
@Composable
fun ReminderDateTile(date: LocalDate, dimmed: Boolean, modifier: Modifier = Modifier) {
    val reduced = LocalReducedMotion.current
    val container by animateColorAsState(
        targetValue = if (dimmed) MaterialTheme.colorScheme.surfaceContainerHighest else MaterialTheme.colorScheme.secondaryContainer,
        animationSpec = Motion.tween(reduced, Motion.DURATION_SHORT),
        label = "date tile",
    )
    val content by animateColorAsState(
        targetValue = if (dimmed) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSecondaryContainer,
        animationSpec = Motion.tween(reduced, Motion.DURATION_SHORT),
        label = "date tile text",
    )
    val locale = Locale.getDefault()
    Column(
        modifier = modifier
            .defaultMinSize(minWidth = ReminderTileSize, minHeight = ReminderTileSize)
            .clip(MaterialTheme.shapes.small)
            .background(container)
            .clearAndSetSemantics {}
            .padding(horizontal = Dimens.space4, vertical = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = date.dayOfMonth.toString(),
            style = MaterialTheme.typography.titleLarge.tabularNumbers(),
            color = content,
            maxLines = 1,
        )
        Text(
            text = date.month.getDisplayName(TextStyle.SHORT, locale).uppercase(locale),
            style = MaterialTheme.typography.labelSmall,
            color = content,
            maxLines = 1,
        )
    }
}

/** Same footprint as [ReminderDateTile], holding an icon instead of a date. */
@Composable
fun ReminderIconTile(icon: ImageVector, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(ReminderTileSize)
            .clip(MaterialTheme.shapes.small)
            .background(MaterialTheme.colorScheme.secondaryContainer),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSecondaryContainer)
    }
}

@ThemePreviews
@Composable
private fun ReminderRowPreview() {
    val today = LocalDate.of(2026, 12, 4)
    PreviewSurface {
        Column {
            ReminderRow(
                reminder = Reminder(id = 1, documentId = 1, type = ReminderType.EXPIRY, offsetDays = 7, triggerDate = today.plusDays(3)),
                today = today,
                documentTitle = "Car insurance",
                onToggle = {},
                onDelete = {},
            )
            ReminderRow(
                reminder = Reminder(
                    id = 2,
                    documentId = 1,
                    type = ReminderType.CUSTOM,
                    triggerDate = today.plusDays(40),
                    message = "Renew the policy",
                    repeat = ReminderRepeat.YEARLY,
                    isEnabled = false,
                ),
                today = today,
                onToggle = {},
                onDelete = {},
            )
        }
    }
}
