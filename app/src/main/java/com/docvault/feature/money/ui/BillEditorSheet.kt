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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.docvault.R
import com.docvault.core.designsystem.Dimens
import com.docvault.core.designsystem.component.DateField
import com.docvault.core.designsystem.component.DocVaultBottomSheet
import com.docvault.core.designsystem.component.DocVaultFilterChip
import com.docvault.core.designsystem.component.DocVaultSheetScope
import com.docvault.core.designsystem.component.LedgerSwitchRow
import com.docvault.core.designsystem.component.SheetPadding
import com.docvault.core.designsystem.tabularNumbers
import com.docvault.core.designsystem.urgencyColors
import com.docvault.core.util.DateFormatting
import com.docvault.core.util.Money
import com.docvault.feature.documents.domain.ExpiryUrgency
import com.docvault.feature.money.domain.CommitmentFrequency

/** Shows the bill sheet while [viewModel] has it open (section 17 part B). */
@Composable
fun BillEditorHost(viewModel: BillEditorViewModel, onOpenDocument: (Long) -> Unit = {}) {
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
                BillEditorEvent.Saved -> {
                    haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                    currentSheet?.closeThen() ?: viewModel.close()
                }
                // The fields that can be wrong are at the top. TalkBack stays on Save, so the first
                // error is spoken here, on every try (as in quick add).
                is BillEditorEvent.Invalid -> {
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
        title = stringResource(if (state.form.isNew) R.string.bills_add else R.string.bills_edit),
    ) {
        val sheet = this
        sheetScope = sheet
        Column(Modifier.verticalScroll(scroll)) {
            BillFormFields(state = state, viewModel = viewModel, onOpenDocument = { id -> sheet.closeThen { onOpenDocument(id) } })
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

    state.accountDraft?.let { draft ->
        AccountEditorDialog(
            draft = draft,
            onChange = viewModel::updateAccountDraft,
            onSave = viewModel::saveAccountDraft,
            onDismiss = viewModel::dismissAccountDraft,
        )
    }
}

@StringRes
private fun BillError.messageRes(): Int = when (this) {
    BillError.NAME -> R.string.bills_error_name
    BillError.AMOUNT -> R.string.money_amount_error
    BillError.DATE -> R.string.bills_error_date
    BillError.END -> R.string.bills_error_end
}

@Composable
private fun BillFormFields(state: BillEditorUiState, viewModel: BillEditorViewModel, onOpenDocument: (Long) -> Unit) {
    val form = state.form
    val edge = Modifier.padding(horizontal = SheetPadding)
    val chipsPadding = PaddingValues(horizontal = SheetPadding)
    val nameFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        if (form.isNew && form.title.isEmpty()) nameFocus.requestFocus()
    }
    Column(verticalArrangement = Arrangement.spacedBy(Dimens.space12)) {
        val nameError = errorText(BillError.NAME, state)
        OutlinedTextField(
            value = form.title,
            onValueChange = { value -> viewModel.updateForm { it.copy(title = value) } },
            label = { Text(stringResource(R.string.bills_name)) },
            placeholder = { Text(stringResource(R.string.bills_name_hint)) },
            singleLine = true,
            isError = nameError != null,
            supportingText = nameError?.let { { Text(it) } },
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
            modifier = edge.fillMaxWidth().focusRequester(nameFocus).semantics { nameError?.let { error(it) } },
        )
        if (!form.varies) {
            val amountError = errorText(BillError.AMOUNT, state)
            val symbol = remember(form.currencyCode) { Money.currencyOrNull(form.currencyCode)?.symbol ?: form.currencyCode }
            OutlinedTextField(
                value = form.amount,
                onValueChange = { value -> viewModel.updateForm { it.copy(amount = value.filter { c -> c.isDigit() || c == '.' || c == ',' }) } },
                label = { Text(stringResource(R.string.money_amount)) },
                prefix = { Text(symbol) },
                textStyle = MaterialTheme.typography.bodyLarge.tabularNumbers(),
                singleLine = true,
                isError = amountError != null,
                supportingText = amountError?.let { { Text(it) } },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
                modifier = edge.fillMaxWidth().semantics { amountError?.let { error(it) } },
            )
        }
        LedgerSwitchRow(
            title = stringResource(R.string.bills_amount_varies),
            icon = painterResource(R.drawable.ic_money_percent),
            summary = stringResource(R.string.bills_amount_varies_hint),
            checked = form.varies,
            onCheckedChange = { on -> viewModel.updateForm { it.copy(varies = on) } },
            modifier = edge,
        )

        FieldTitle(stringResource(R.string.bills_how_often), edge)
        LazyRow(
            state = rememberChipRowState(CommitmentFrequency.entries.indexOf(form.frequency)),
            contentPadding = chipsPadding,
            horizontalArrangement = Arrangement.spacedBy(Dimens.space8),
        ) {
            items(CommitmentFrequency.entries) { frequency ->
                DocVaultFilterChip(
                    selected = form.frequency == frequency,
                    onClick = { viewModel.updateForm { it.copy(frequency = frequency) } },
                    label = stringResource(frequency.labelRes()),
                )
            }
        }
        DueDates(state, viewModel, edge)

        LedgerSwitchRow(
            title = stringResource(R.string.bills_auto_debit),
            icon = painterResource(R.drawable.ic_money_bank),
            summary = stringResource(if (form.varies) R.string.bills_auto_debit_varies_hint else R.string.bills_auto_debit_hint),
            checked = form.autoDebit,
            onCheckedChange = { on -> viewModel.updateForm { it.copy(autoDebit = on) } },
            modifier = edge,
        )
        // An auto-debit has its own notice the day before (D165).
        if (!form.autoDebit) {
            RemindChips(
                selected = form.remindDaysBefore,
                defaultDays = state.defaultRemindDays,
                contentPadding = chipsPadding,
                onPick = { days -> viewModel.updateForm { it.copy(remindDaysBefore = days) } },
            )
        }

        CategoryChips(
            categories = state.categories,
            selectedId = form.categoryId,
            onPick = { id -> viewModel.updateForm { it.copy(categoryId = id) } },
            contentPadding = chipsPadding,
        )
        AccountChips(
            title = stringResource(R.string.money_paid_with),
            paidWith = state.paidWith,
            selectedId = form.accountId,
            onPick = viewModel::pickAccount,
            onAdd = viewModel::startAddAccount,
            contentPadding = chipsPadding,
        )
        if (state.people.isNotEmpty()) {
            PersonChips(
                people = state.people,
                selectedId = form.personId,
                onPick = { id -> viewModel.updateForm { it.copy(personId = id) } },
                contentPadding = chipsPadding,
            )
        }
        form.documentId?.let { documentId ->
            LinkedTile(
                title = form.documentTitle ?: stringResource(R.string.money_linked_document),
                supporting = stringResource(R.string.money_linked_document),
                onOpen = { onOpenDocument(documentId) },
                onRemove = { viewModel.updateForm { it.copy(documentId = null, documentTitle = null) } },
                removeLabel = stringResource(R.string.money_unlink_document),
                modifier = edge,
            )
        }
    }
}

@Composable
private fun errorText(error: BillError, state: BillEditorUiState): String? =
    if (error in state.errors) stringResource(error.messageRes()) else null

/** The first due and the end, with the dates they lead to and a warning when the first has passed. */
@Composable
private fun DueDates(state: BillEditorUiState, viewModel: BillEditorViewModel, modifier: Modifier) {
    val form = state.form
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Dimens.space8)) {
        DateField(
            // Dues count from this day, so a new bill starts with its next one.
            label = stringResource(if (form.isNew) R.string.bills_next_due_field else R.string.bills_first_due_field),
            date = form.firstDue,
            onDateChange = { date -> viewModel.updateForm { it.withFirstDue(date) } },
            modifier = Modifier.fillMaxWidth(),
        )
        errorText(BillError.DATE, state)?.let { FormError(it) }
        if (form.canBeLastDay) {
            LedgerSwitchRow(
                title = stringResource(R.string.bills_last_day),
                icon = painterResource(R.drawable.ic_money_repeat),
                checked = form.dueDay == BillForm.LAST_DAY,
                onCheckedChange = { on ->
                    viewModel.updateForm { it.copy(dueDay = if (on) BillForm.LAST_DAY else it.firstDue?.dayOfMonth ?: it.dueDay) }
                },
            )
        }
        val schedule = state.schedule
        if (schedule.next.isNotEmpty()) {
            val dates = schedule.next.joinToString(" · ") { DateFormatting.format(it) }
            val passed = form.firstDue?.let { it < state.today } == true
            Text(
                text = stringResource(if (passed) R.string.bills_next else R.string.bills_then, dates),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (schedule.pastCount > 0) {
            Text(
                text = pluralStringResource(
                    if (schedule.pastIsRecorded) R.plurals.bills_past_recorded else R.plurals.bills_past_overdue,
                    schedule.pastCount,
                    schedule.pastCount,
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = urgencyColors(ExpiryUrgency.WITHIN_7_DAYS).accent,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
        DateField(
            label = stringResource(R.string.bills_end_field),
            date = form.endDate,
            onDateChange = { date -> viewModel.updateForm { it.copy(endDate = date) } },
            modifier = Modifier.fillMaxWidth(),
        )
        errorText(BillError.END, state)?.let { FormError(it) }
    }
}

@Composable
internal fun FormError(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
}

private val REMIND_CHOICES = listOf(0, 1, 3, 5, 7, 14, 30)

/** As in Settings, on the day, or a number of days before. */
@Composable
internal fun RemindChips(selected: Int?, defaultDays: Int, contentPadding: PaddingValues, onPick: (Int?) -> Unit) {
    // The stored number may not be among the choices (a restored bill).
    val choices: List<Int?> = listOf(null) + (REMIND_CHOICES + listOfNotNull(selected)).distinct().sorted()
    Column(verticalArrangement = Arrangement.spacedBy(Dimens.space12)) {
        FieldTitle(stringResource(R.string.bills_remind), Modifier.padding(contentPadding))
        LazyRow(
            state = rememberChipRowState(choices.indexOf(selected)),
            contentPadding = contentPadding,
            horizontalArrangement = Arrangement.spacedBy(Dimens.space8),
        ) {
            items(choices) { days ->
                DocVaultFilterChip(
                    selected = days == selected,
                    onClick = { onPick(days) },
                    label = when (days) {
                        null -> stringResource(R.string.bills_remind_default, remindDaysText(defaultDays))
                        0 -> stringResource(R.string.bills_remind_on_day)
                        else -> remindDaysText(days)
                    },
                )
            }
        }
    }
}

/** "3 days before", also for Settings. */
@Composable
internal fun remindDaysText(days: Int): String = pluralStringResource(R.plurals.bills_remind_days, days, days)

/** "Monthly" … "Yearly". */
@StringRes
internal fun CommitmentFrequency.labelRes(): Int = when (this) {
    CommitmentFrequency.MONTHLY -> R.string.bills_frequency_monthly
    CommitmentFrequency.QUARTERLY -> R.string.bills_frequency_quarterly
    CommitmentFrequency.HALF_YEARLY -> R.string.bills_frequency_half_yearly
    CommitmentFrequency.YEARLY -> R.string.bills_frequency_yearly
}
