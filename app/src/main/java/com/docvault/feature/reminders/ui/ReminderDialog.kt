package com.docvault.feature.reminders.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import com.docvault.R
import com.docvault.core.designsystem.component.DateField
import com.docvault.feature.reminders.domain.Reminder
import com.docvault.feature.reminders.domain.ReminderRepeat
import java.time.LocalDate

/**
 * Add ([initial] == null) or edit a custom reminder: date, optional message, repeat.
 * The date must be today or later (an edited reminder may keep its current date).
 */
@Composable
fun ReminderDialog(
    initial: Reminder?,
    today: LocalDate,
    onSave: (date: LocalDate, message: String, repeat: ReminderRepeat) -> Unit,
    onDismiss: () -> Unit,
) {
    var epochDay by rememberSaveable { mutableStateOf(initial?.triggerDate?.toEpochDay()) }
    var message by rememberSaveable { mutableStateOf(initial?.message.orEmpty()) }
    var repeat by rememberSaveable { mutableStateOf(initial?.repeat ?: ReminderRepeat.NONE) }

    val date = epochDay?.let(LocalDate::ofEpochDay)
    val inPast = date != null && date < today && date != initial?.triggerDate

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(stringResource(if (initial == null) R.string.reminder_add_title else R.string.reminder_edit_title))
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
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
                Text(stringResource(R.string.reminder_field_repeat), style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ReminderRepeat.entries.forEach { option ->
                        FilterChip(
                            selected = repeat == option,
                            onClick = { repeat = option },
                            label = { Text(repeatOptionLabel(option)) },
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { date?.let { onSave(it, message, repeat) } },
                enabled = date != null && !inPast,
            ) { Text(stringResource(R.string.action_save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}

@Composable
private fun repeatOptionLabel(repeat: ReminderRepeat): String = when (repeat) {
    ReminderRepeat.NONE -> stringResource(R.string.reminder_repeat_none)
    ReminderRepeat.MONTHLY -> stringResource(R.string.reminder_repeat_option_monthly)
    ReminderRepeat.YEARLY -> stringResource(R.string.reminder_repeat_option_yearly)
}

private const val MAX_MESSAGE = 200
