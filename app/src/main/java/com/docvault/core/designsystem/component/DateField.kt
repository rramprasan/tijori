package com.docvault.core.designsystem.component

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.docvault.R
import com.docvault.core.util.DateFormatting
import java.time.LocalDate

/**
 * A read-only text field showing [date]; tapping it opens a Material 3 date picker.
 * The trailing button clears the date (or opens the picker when empty).
 *
 * @param ledger an underlined field on the page ([ledgerFieldColors]) instead of an outlined box.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateField(
    label: String,
    date: LocalDate?,
    onDateChange: (LocalDate?) -> Unit,
    modifier: Modifier = Modifier,
    supportingText: String? = null,
    ledger: Boolean = false,
) {
    var showPicker by rememberSaveable { mutableStateOf(false) }
    val interactionSource = remember { MutableInteractionSource() }

    LaunchedEffect(interactionSource) {
        interactionSource.interactions.collect { interaction ->
            if (interaction is PressInteraction.Release) showPicker = true
        }
    }

    val trailingIcon: @Composable () -> Unit = {
        if (date != null) {
            IconButton(onClick = { onDateChange(null) }) {
                Icon(Icons.Filled.Clear, contentDescription = stringResource(R.string.date_field_clear, label))
            }
        } else {
            IconButton(onClick = { showPicker = true }) {
                Icon(Icons.Outlined.DateRange, contentDescription = stringResource(R.string.date_field_pick, label))
            }
        }
    }
    val value = date?.let(DateFormatting::format).orEmpty()
    val placeholder: @Composable () -> Unit = { Text(stringResource(R.string.date_field_placeholder)) }
    val supporting: (@Composable () -> Unit)? = supportingText?.let { { Text(it) } }
    if (ledger) {
        TextField(
            value = value,
            onValueChange = {},
            readOnly = true,
            singleLine = true,
            label = { Text(label) },
            placeholder = placeholder,
            supportingText = supporting,
            trailingIcon = trailingIcon,
            colors = ledgerFieldColors(),
            interactionSource = interactionSource,
            modifier = modifier,
        )
    } else {
        OutlinedTextField(
            value = value,
            onValueChange = {},
            readOnly = true,
            singleLine = true,
            label = { Text(label) },
            placeholder = placeholder,
            supportingText = supporting,
            trailingIcon = trailingIcon,
            interactionSource = interactionSource,
            modifier = modifier,
        )
    }

    if (showPicker) {
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = (date ?: LocalDate.now()).let(DateFormatting::toPickerMillis),
        )
        DatePickerDialog(
            onDismissRequest = { showPicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let { onDateChange(DateFormatting.fromPickerMillis(it)) }
                        showPicker = false
                    },
                    enabled = pickerState.selectedDateMillis != null,
                ) { Text(stringResource(R.string.action_ok)) }
            },
            dismissButton = {
                TextButton(onClick = { showPicker = false }) { Text(stringResource(R.string.action_cancel)) }
            },
        ) {
            DatePicker(state = pickerState)
        }
    }
}
