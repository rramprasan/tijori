package com.docvault.feature.money.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.docvault.R
import com.docvault.core.designsystem.Dimens
import com.docvault.core.designsystem.component.DateField
import com.docvault.core.designsystem.component.DocVaultBottomSheet
import com.docvault.core.designsystem.component.DocVaultSheetScope
import com.docvault.core.designsystem.component.SheetPadding
import com.docvault.core.designsystem.numeralMedium
import com.docvault.core.designsystem.tabularNumbers
import com.docvault.core.util.Money
import com.docvault.feature.money.domain.DebtDirection

/** Shows the lend & borrow sheet while [viewModel] has it open (section 17 part D). */
@Composable
fun DebtEditorHost(viewModel: DebtEditorViewModel) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    if (!uiState.open) return
    val state = viewModel.typed(uiState)
    val resources = LocalResources.current
    val haptics = LocalHapticFeedback.current
    val view = LocalView.current
    val scroll = rememberScrollState()
    var sheetScope by remember { mutableStateOf<DocVaultSheetScope?>(null) }
    val currentSheet by rememberUpdatedState(sheetScope)

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                DebtEditorEvent.Saved -> {
                    haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                    currentSheet?.closeThen() ?: viewModel.close()
                }
                // TalkBack stays on Save, so the first error is spoken here, on every try (as in quick add).
                is DebtEditorEvent.Invalid -> {
                    scroll.animateScrollTo(0)
                    event.errors.minOrNull()?.let { error ->
                        @Suppress("DEPRECATION")
                        view.announceForAccessibility(resources.getString(error.messageRes()))
                    }
                }
            }
        }
    }

    DocVaultBottomSheet(
        onDismiss = viewModel::close,
        title = stringResource(if (state.form.isNew) R.string.debt_add_title else R.string.debt_edit_title),
    ) {
        val sheet = this
        sheetScope = sheet
        Column(Modifier.verticalScroll(scroll)) {
            DebtFormFields(state, viewModel)
            FlowRow(
                modifier = Modifier.fillMaxWidth().padding(horizontal = SheetPadding).padding(top = Dimens.space16),
                horizontalArrangement = Arrangement.spacedBy(Dimens.space8, Alignment.End),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = { sheet.closeThen() }) { Text(stringResource(R.string.action_cancel)) }
                Button(onClick = viewModel::save, enabled = !state.saving) { Text(stringResource(R.string.action_save)) }
            }
        }
    }
}

@StringRes
private fun DebtError.messageRes(): Int = when (this) {
    DebtError.NAME -> R.string.debt_error_name
    DebtError.AMOUNT -> R.string.money_amount_error
    DebtError.REPAID -> R.string.debt_error_repaid
}

@StringRes
internal fun DebtDirection.labelRes(): Int = when (this) {
    DebtDirection.LENT -> R.string.debt_direction_lent
    DebtDirection.BORROWED -> R.string.debt_direction_borrowed
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DebtFormFields(state: DebtEditorUiState, viewModel: DebtEditorViewModel) {
    val form = state.form
    val edge = Modifier.padding(horizontal = SheetPadding)
    val nameFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        if (form.isNew) nameFocus.requestFocus()
    }
    val lent = form.direction == DebtDirection.LENT
    Column(verticalArrangement = Arrangement.spacedBy(Dimens.space12)) {
        // Lent · Borrowed
        SingleChoiceSegmentedButtonRow(edge.fillMaxWidth()) {
            DebtDirection.entries.forEachIndexed { index, direction ->
                SegmentedButton(
                    selected = form.direction == direction,
                    onClick = { viewModel.updateForm { it.copy(direction = direction) } },
                    shape = SegmentedButtonDefaults.itemShape(index, DebtDirection.entries.size),
                ) { Text(stringResource(direction.labelRes()), maxLines = 1) }
            }
        }

        val nameError = errorText(DebtError.NAME, state)
        Column(verticalArrangement = Arrangement.spacedBy(Dimens.space4)) {
            OutlinedTextField(
                value = form.name,
                onValueChange = { value -> viewModel.updateForm { it.copy(name = value) } },
                label = { Text(stringResource(if (lent) R.string.debt_name_lent else R.string.debt_name_borrowed)) },
                placeholder = { Text(stringResource(R.string.debt_name_hint)) },
                singleLine = true,
                isError = nameError != null,
                supportingText = nameError?.let { { Text(it) } },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Next),
                modifier = edge.fillMaxWidth().focusRequester(nameFocus).semantics { nameError?.let { error(it) } },
            )
            // Names used before: lending to the same people again is common.
            if (state.names.isNotEmpty()) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = SheetPadding),
                    horizontalArrangement = Arrangement.spacedBy(Dimens.space8),
                ) {
                    items(state.names, key = { it }) { name ->
                        SuggestionChip(onClick = { viewModel.updateForm { it.copy(name = name) } }, label = { Text(name) })
                    }
                }
            }
        }

        val amountError = errorText(DebtError.AMOUNT, state)
        val symbol = remember(form.currencyCode) { Money.currencyOrNull(form.currencyCode)?.symbol ?: form.currencyCode }
        OutlinedTextField(
            value = form.amount,
            onValueChange = { value -> viewModel.updateForm { it.copy(amount = value.filter { c -> c.isDigit() || c == '.' || c == ',' }) } },
            label = { Text(stringResource(R.string.money_amount)) },
            prefix = { Text(symbol, style = MaterialTheme.typography.numeralMedium) },
            textStyle = MaterialTheme.typography.numeralMedium.tabularNumbers(),
            singleLine = true,
            isError = amountError != null,
            supportingText = amountError?.let { { Text(it) } },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
            modifier = edge.fillMaxWidth().semantics { amountError?.let { error(it) } },
        )

        // What came back so far: only when editing; a new one starts at nothing ("Got back…" adds to it).
        if (!form.isNew) {
            val repaidError = errorText(DebtError.REPAID, state)
            OutlinedTextField(
                value = form.repaid,
                onValueChange = { value -> viewModel.updateForm { it.copy(repaid = value.filter { c -> c.isDigit() || c == '.' || c == ',' }) } },
                label = { Text(stringResource(if (lent) R.string.debt_repaid_lent else R.string.debt_repaid_borrowed)) },
                prefix = { Text(symbol) },
                textStyle = MaterialTheme.typography.bodyLarge.tabularNumbers(),
                singleLine = true,
                isError = repaidError != null,
                supportingText = repaidError?.let { { Text(it) } },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
                modifier = edge.fillMaxWidth().semantics { repaidError?.let { error(it) } },
            )
        }

        DateChips(date = form.date, onDate = { date -> viewModel.updateForm { it.copy(date = date) } }, contentPadding = PaddingValues(horizontal = SheetPadding))

        DateField(
            label = stringResource(R.string.debt_remind_field),
            date = form.remindOn,
            onDateChange = { date -> viewModel.updateForm { it.copy(remindOn = date) } },
            supportingText = stringResource(R.string.debt_remind_hint),
            modifier = edge.fillMaxWidth(),
        )

        OutlinedTextField(
            value = form.note,
            onValueChange = { value -> viewModel.updateForm { it.copy(note = value) } },
            label = { Text(stringResource(R.string.money_note)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
            modifier = edge.fillMaxWidth(),
        )
    }
}

@Composable
private fun errorText(error: DebtError, state: DebtEditorUiState): String? =
    if (error in state.errors) stringResource(error.messageRes()) else null
