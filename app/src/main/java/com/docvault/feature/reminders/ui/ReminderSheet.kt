package com.docvault.feature.reminders.ui

import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import com.docvault.core.designsystem.component.DocVaultFilterChip
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.docvault.R
import com.docvault.core.designsystem.Dimens
import com.docvault.core.designsystem.PreviewSurface
import com.docvault.core.designsystem.ThemePreviews
import com.docvault.core.designsystem.component.DateField
import com.docvault.core.designsystem.component.DocVaultBottomSheet
import com.docvault.core.designsystem.component.SheetPadding
import com.docvault.feature.reminders.domain.Reminder
import com.docvault.feature.reminders.domain.ReminderRepeat
import java.time.LocalDate

/**
 * Add ([initial] == null) or edit a custom reminder in a bottom sheet (section 11, group B):
 * date, optional message, repeat, and a full-width Save. Swipe down or tap outside to cancel.
 * The date must be today or later (an edited reminder may keep its current date).
 */
@Composable
fun ReminderSheet(
    initial: Reminder?,
    today: LocalDate,
    onSave: (date: LocalDate, message: String, repeat: ReminderRepeat) -> Unit,
    onDismiss: () -> Unit,
) {
    DocVaultBottomSheet(
        onDismiss = onDismiss,
        title = stringResource(if (initial == null) R.string.reminder_add_title else R.string.reminder_edit_title),
    ) {
        val sheet = this
        ReminderForm(
            initial = initial,
            today = today,
            onSave = { date, message, repeat -> sheet.closeThen { onSave(date, message, repeat) } },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReminderForm(
    initial: Reminder?,
    today: LocalDate,
    onSave: (date: LocalDate, message: String, repeat: ReminderRepeat) -> Unit,
) {
    var epochDay by rememberSaveable { mutableStateOf(initial?.triggerDate?.toEpochDay()) }
    var message by rememberSaveable { mutableStateOf(initial?.message.orEmpty()) }
    var repeat by rememberSaveable { mutableStateOf(initial?.repeat ?: ReminderRepeat.NONE) }
    val haptics = LocalHapticFeedback.current

    val date = epochDay?.let(LocalDate::ofEpochDay)
    val inPast = date != null && date < today && date != initial?.triggerDate

    Column(
        modifier = Modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = SheetPadding),
        verticalArrangement = Arrangement.spacedBy(Dimens.space12),
    ) {
        DateField(
            label = stringResource(R.string.reminder_field_date),
            date = date,
            onDateChange = { epochDay = it?.toEpochDay() },
            supportingText = if (inPast) stringResource(R.string.reminder_error_past) else null,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = message,
            onValueChange = { message = it.take(MAX_MESSAGE) },
            label = { Text(stringResource(R.string.reminder_field_message)) },
            placeholder = { Text(stringResource(R.string.reminder_field_message_hint)) },
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            maxLines = 3,
            modifier = Modifier.fillMaxWidth(),
        )
        Text(
            text = stringResource(R.string.reminder_field_repeat),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Dimens.space8)) {
            ReminderRepeat.entries.forEach { option ->
                DocVaultFilterChip(
                    selected = repeat == option,
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        repeat = option
                    },
                    label = repeatOptionLabel(option),
                )
            }
        }
        Button(
            onClick = { date?.let { onSave(it, message, repeat) } },
            enabled = date != null && !inPast,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = Dimens.space8)
                .heightIn(min = 56.dp),
        ) { Text(stringResource(R.string.action_save), style = MaterialTheme.typography.titleMedium) }
    }
}

@Composable
private fun repeatOptionLabel(repeat: ReminderRepeat): String = when (repeat) {
    ReminderRepeat.NONE -> stringResource(R.string.reminder_repeat_none)
    ReminderRepeat.MONTHLY -> stringResource(R.string.reminder_repeat_option_monthly)
    ReminderRepeat.YEARLY -> stringResource(R.string.reminder_repeat_option_yearly)
}

private const val MAX_MESSAGE = 200

@ThemePreviews
@Composable
private fun ReminderFormPreview() {
    PreviewSurface {
        Column(Modifier.padding(vertical = Dimens.space16)) {
            ReminderForm(initial = null, today = LocalDate.of(2026, 12, 5), onSave = { _, _, _ -> })
        }
    }
}
