package com.docvault.feature.money.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.docvault.R
import com.docvault.core.designsystem.Dimens
import com.docvault.core.designsystem.PreviewSurface
import com.docvault.core.designsystem.ThemePreviews
import com.docvault.core.designsystem.component.ConfirmDialog
import com.docvault.core.designsystem.component.DateField
import com.docvault.core.designsystem.component.DocVaultBottomSheet
import com.docvault.core.designsystem.component.DocVaultSheetScope
import com.docvault.core.designsystem.component.SheetPadding
import com.docvault.core.designsystem.tabularNumbers
import com.docvault.core.util.DateFormatting
import com.docvault.core.util.Money
import com.docvault.feature.money.domain.LoanComparison
import com.docvault.feature.money.domain.LoanRecord
import com.docvault.feature.money.domain.PrepayMode
import kotlin.math.abs

/** The Prepay, Rate changed and Close loan sheets, and the questions before taking one back. */
@Composable
internal fun LoanSheetsHost(viewModel: LoanViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val undo by viewModel.undo.collectAsStateWithLifecycle()
    val record = state.loan?.record ?: return
    viewModel.sheet?.let { LoanSheetContent(it, state, record, viewModel) }
    undo?.let { UndoDialog(it, record, onConfirm = viewModel::confirmUndo, onDismiss = viewModel::dismissUndo) }
}

@Composable
private fun LoanSheetContent(sheet: LoanSheet, state: LoanUiState, record: LoanRecord, viewModel: LoanViewModel) {
    val paidWith by viewModel.paidWithOptions.collectAsStateWithLifecycle()
    val haptics = LocalHapticFeedback.current
    var sheetScope by remember { mutableStateOf<DocVaultSheetScope?>(null) }
    val currentScope by rememberUpdatedState(sheetScope)
    LaunchedEffect(viewModel) {
        viewModel.saved.collect {
            haptics.performHapticFeedback(HapticFeedbackType.Confirm)
            currentScope?.closeThen() ?: viewModel.close()
        }
    }
    DocVaultBottomSheet(onDismiss = viewModel::close, title = stringResource(sheet.action.titleRes())) {
        val scope = this
        sheetScope = scope
        Column(Modifier.verticalScroll(rememberScrollState())) {
            Column(verticalArrangement = Arrangement.spacedBy(Dimens.space12)) {
                when (sheet.action) {
                    LoanAction.PREPAY -> PrepayFields(sheet, record, viewModel)
                    LoanAction.RATE -> RateFields(sheet, record, viewModel)
                    LoanAction.CLOSE -> CloseFields(sheet, state, record, viewModel)
                }
                val options = paidWith
                val pays = sheet.action == LoanAction.PREPAY || (sheet.action == LoanAction.CLOSE && sheet.paidOff)
                if (pays && options != null) {
                    AccountChips(
                        title = stringResource(R.string.money_paid_with),
                        paidWith = options,
                        selectedId = sheet.accountId,
                        onPick = viewModel::pickAccount,
                        onAdd = viewModel::startAddAccount,
                        contentPadding = PaddingValues(horizontal = SheetPadding),
                    )
                }
            }
            FlowRow(
                modifier = Modifier.fillMaxWidth().padding(horizontal = SheetPadding).padding(top = Dimens.space16),
                horizontalArrangement = Arrangement.spacedBy(Dimens.space8, Alignment.End),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = { scope.closeThen() }) { Text(stringResource(R.string.action_cancel)) }
                Button(onClick = viewModel::save, enabled = !sheet.saving) { Text(stringResource(sheet.action.confirmRes())) }
            }
        }
    }
    sheet.accountDraft?.let { draft ->
        AccountEditorDialog(
            draft = draft,
            onChange = viewModel::updateAccountDraft,
            onSave = viewModel::saveAccountDraft,
            onDismiss = viewModel::dismissAccountDraft,
        )
    }
}

@StringRes
private fun LoanAction.titleRes(): Int = when (this) {
    LoanAction.PREPAY -> R.string.loan_prepay
    LoanAction.RATE -> R.string.loan_rate_changed
    LoanAction.CLOSE -> R.string.loan_close
}

@StringRes
private fun LoanAction.confirmRes(): Int = when (this) {
    LoanAction.PREPAY -> R.string.loan_prepay_record
    LoanAction.RATE -> R.string.action_save
    LoanAction.CLOSE -> R.string.loan_close
}

private val Edge = Modifier.padding(horizontal = SheetPadding)

@Composable
private fun PrepayFields(sheet: LoanSheet, record: LoanRecord, viewModel: LoanViewModel) {
    val currency = record.loan.currencyCode
    val owed = sheet.date?.let { record.plan.owedOn(it) } ?: 0
    AmountField(
        value = sheet.amount,
        onValueChange = { value -> viewModel.update { it.copy(amount = value) } },
        label = stringResource(R.string.money_amount),
        currencyCode = currency,
        error = when {
            LoanSheetError.AMOUNT in sheet.errors -> stringResource(R.string.money_amount_error)
            LoanSheetError.AMOUNT_TOO_HIGH in sheet.errors -> stringResource(R.string.loan_error_prepay_high)
            else -> null
        },
        hint = stringResource(R.string.loan_owed_amount, MoneyText.amount(owed, currency)),
    )
    sheet.date?.let { date ->
        DateChips(date = date, onDate = { day -> viewModel.update { it.copy(date = day) } }, contentPadding = PaddingValues(horizontal = SheetPadding))
    }
    ModeChoice(sheet, record, viewModel)
}

@Composable
private fun RateFields(sheet: LoanSheet, record: LoanRecord, viewModel: LoanViewModel) {
    val error = if (LoanSheetError.RATE in sheet.errors) stringResource(R.string.loan_error_rate) else null
    OutlinedTextField(
        value = sheet.rate,
        onValueChange = { value -> viewModel.update { it.copy(rate = value.filter(::isAmountChar)) } },
        label = { Text(stringResource(R.string.loan_new_rate)) },
        suffix = { Text("%") },
        singleLine = true,
        textStyle = MaterialTheme.typography.bodyLarge.tabularNumbers(),
        isError = error != null,
        supportingText = error?.let { { Text(it) } },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
        modifier = Edge.fillMaxWidth().semantics { error?.let { error(it) } },
    )
    Column(Edge) {
        DateField(
            label = stringResource(R.string.loan_rate_from),
            date = sheet.date,
            onDateChange = { day -> viewModel.update { it.copy(date = day) } },
            modifier = Modifier.fillMaxWidth(),
        )
        if (LoanSheetError.DATE in sheet.errors) FormError(stringResource(R.string.loan_error_date))
    }
    ModeChoice(sheet, record, viewModel)
}

/** The two ways it can go, side by side with what each one means; the bank decides which it is. */
@Composable
private fun ModeChoice(sheet: LoanSheet, record: LoanRecord, viewModel: LoanViewModel) {
    val shorter = remember(sheet.amount, sheet.rate, sheet.date, record) {
        sheet.toEvent(record, PrepayMode.REDUCE_TENURE)?.let { LoanComparison.of(record, it) }
    }
    val lower = remember(sheet.amount, sheet.rate, sheet.date, sheet.bankEmi, record) {
        sheet.toEvent(record, PrepayMode.REDUCE_EMI)?.let { LoanComparison.of(record, it) }
    }
    val ready = sheet.toEvent(record, withBankEmi = false) != null
    val stacked = LocalDensity.current.fontScale >= STACKED_FONT_SCALE
    val options = listOf(PrepayMode.REDUCE_TENURE to shorter, PrepayMode.REDUCE_EMI to lower)
    val pick = { mode: PrepayMode -> viewModel.update { it.copy(mode = mode) } }
    Column(Edge.selectableGroup(), verticalArrangement = Arrangement.spacedBy(Dimens.space8)) {
        FieldTitle(stringResource(R.string.loan_mode_title))
        if (stacked) {
            options.forEach { (mode, result) ->
                ModeCard(mode, result, ready, sheet.mode == mode, record.loan.currencyCode, { pick(mode) }, Modifier.fillMaxWidth())
            }
        } else {
            Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(Dimens.space8)) {
                options.forEach { (mode, result) ->
                    ModeCard(
                        mode, result, ready, sheet.mode == mode, record.loan.currencyCode, { pick(mode) },
                        Modifier.weight(1f).fillMaxHeight(),
                    )
                }
            }
        }
        if (LoanSheetError.EMI_TOO_LOW in sheet.errors) FormError(stringResource(R.string.loan_error_emi_low))
    }
    if (sheet.mode == PrepayMode.REDUCE_EMI) {
        AmountField(
            value = sheet.bankEmi,
            onValueChange = { value -> viewModel.update { it.copy(bankEmi = value) } },
            label = stringResource(R.string.loan_bank_emi),
            currencyCode = record.loan.currencyCode,
            error = if (LoanSheetError.EMI in sheet.errors) stringResource(R.string.money_amount_error) else null,
            hint = stringResource(R.string.loan_bank_emi_hint),
        )
    }
}

@Composable
private fun ModeCard(
    mode: PrepayMode,
    result: LoanComparison?,
    ready: Boolean,
    selected: Boolean,
    currencyCode: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = if (selected) scheme.secondaryContainer else scheme.surfaceContainerHigh,
        border = if (selected) BorderStroke(2.dp, scheme.primary) else null,
        modifier = modifier
            .clip(MaterialTheme.shapes.medium)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick),
    ) {
        Column(Modifier.padding(Dimens.space12), verticalArrangement = Arrangement.spacedBy(Dimens.space4)) {
            Text(
                stringResource(if (mode == PrepayMode.REDUCE_TENURE) R.string.loan_mode_tenure else R.string.loan_mode_emi),
                style = MaterialTheme.typography.labelMedium,
                color = if (selected) scheme.onSecondaryContainer else scheme.onSurfaceVariant,
            )
            when {
                !ready -> Unit
                result == null -> Text(stringResource(R.string.loan_error_emi_low), style = MaterialTheme.typography.bodyMedium)
                else -> {
                    Text(
                        text = if (mode == PrepayMode.REDUCE_TENURE) monthsText(result.emisSaved) else stringResource(
                            R.string.loan_result_emi,
                            MoneyText.amount(result.emiMinor, currencyCode),
                        ),
                        style = MaterialTheme.typography.titleMedium.tabularNumbers(),
                    )
                    Text(interestText(result.interestSavedMinor, currencyCode), style = MaterialTheme.typography.bodyMedium.tabularNumbers())
                }
            }
        }
    }
}

/** "Finish 7 months sooner", "14 months longer" or "Same last EMI". */
@Composable
private fun monthsText(emisSaved: Int): String = when {
    emisSaved > 0 -> pluralStringResource(R.plurals.loan_result_sooner, emisSaved, emisSaved)
    emisSaved < 0 -> pluralStringResource(R.plurals.loan_result_longer, -emisSaved, -emisSaved)
    else -> stringResource(R.string.loan_result_same)
}

/** "Saves ₹1,12,000 interest" or "₹45,000 more interest". */
@Composable
private fun interestText(savedMinor: Long, currencyCode: String): String = stringResource(
    if (savedMinor >= 0) R.string.loan_result_saves else R.string.loan_result_costs,
    MoneyText.whole(abs(savedMinor), currencyCode, symbol = true),
)

@Composable
private fun CloseFields(sheet: LoanSheet, state: LoanUiState, record: LoanRecord, viewModel: LoanViewModel) {
    Column(Edge.selectableGroup(), verticalArrangement = Arrangement.spacedBy(Dimens.space8)) {
        listOf(
            Triple(true, R.string.loan_close_paid, R.string.loan_close_paid_hint),
            Triple(false, R.string.loan_close_finished, R.string.loan_close_finished_hint),
        ).forEach { (paidOff, title, hint) ->
            ChoiceCard(
                title = stringResource(title),
                body = stringResource(hint),
                selected = sheet.paidOff == paidOff,
                onClick = { viewModel.update { it.copy(paidOff = paidOff) } },
            )
        }
    }
    sheet.date?.let { date ->
        DateChips(date = date, onDate = { day -> viewModel.update { it.copy(date = day) } }, contentPadding = PaddingValues(horizontal = SheetPadding))
    }
    val currency = record.loan.currencyCode
    if (sheet.paidOff) {
        val owed = sheet.date?.let { record.plan.owedOn(it) } ?: 0
        AmountField(
            value = sheet.amount,
            onValueChange = { value -> viewModel.update { it.copy(amount = value, amountTyped = true) } },
            label = stringResource(R.string.loan_close_amount),
            currencyCode = currency,
            error = if (LoanSheetError.AMOUNT in sheet.errors) stringResource(R.string.money_amount_error) else null,
            hint = stringResource(R.string.loan_close_amount_hint, MoneyText.amount(owed, currency)),
        )
    }
    val later = sheet.date?.let { day -> state.recordedDates.count { it > day } } ?: 0
    if (later > 0) {
        Text(
            pluralStringResource(R.plurals.loan_close_recorded_later, later, later),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error,
            modifier = Edge.semantics { liveRegion = LiveRegionMode.Polite },
        )
    }
}

@Composable
private fun ChoiceCard(title: String, body: String, selected: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = if (selected) scheme.secondaryContainer else scheme.surfaceContainerHigh,
        border = if (selected) BorderStroke(2.dp, scheme.primary) else null,
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick),
    ) {
        Column(Modifier.padding(Dimens.space12), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(body, style = MaterialTheme.typography.bodySmall, color = if (selected) scheme.onSecondaryContainer else scheme.onSurfaceVariant)
        }
    }
}

private fun isAmountChar(c: Char) = c.isDigit() || c == '.' || c == ','

/** An amount in a sheet, with its [error] or a [hint] below. */
@Composable
internal fun AmountField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    currencyCode: String,
    error: String?,
    hint: String,
) {
    val symbol = remember(currencyCode) { Money.currencyOrNull(currencyCode)?.symbol ?: currencyCode }
    OutlinedTextField(
        value = value,
        onValueChange = { typed -> onValueChange(typed.filter(::isAmountChar)) },
        label = { Text(label) },
        prefix = { Text(symbol) },
        singleLine = true,
        textStyle = MaterialTheme.typography.bodyLarge.tabularNumbers(),
        isError = error != null,
        supportingText = { Text(error ?: hint) },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
        modifier = Edge.fillMaxWidth().semantics { error?.let { error(it) } },
    )
}

@Composable
private fun UndoDialog(undo: LoanUndo, record: LoanRecord, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    val currency = record.loan.currencyCode
    val entry = undo.entry?.let {
        stringResource(R.string.loan_undo_entry, MoneyText.amount(it.amountMinor, it.currencyCode), DateFormatting.format(it.date))
    }
    val event = undo.event
    ConfirmDialog(
        title = if (event != null) stringResource(R.string.loan_undo_title, stepTitle(event, currency)) else stringResource(R.string.loan_reopen_title),
        text = listOfNotNull(stringResource(if (event != null) R.string.loan_undo_body else R.string.loan_reopen_body), entry).joinToString(" "),
        confirmLabel = stringResource(if (event != null) R.string.card_leave_confirm else R.string.loan_reopen),
        destructive = event != null || entry != null,
        onConfirm = onConfirm,
        onDismiss = onDismiss,
    )
}

@ThemePreviews
@Composable
private fun ModeCardsPreview() {
    val record = previewLoan()
    val sheet = LoanSheet(LoanAction.PREPAY, amount = "200000", date = java.time.LocalDate.of(2026, 12, 15))
    PreviewSurface {
        Row(Modifier.padding(Dimens.screenPadding).height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(Dimens.space8)) {
            PrepayMode.entries.forEach { mode ->
                ModeCard(
                    mode = mode,
                    result = sheet.toEvent(record, mode)?.let { LoanComparison.of(record, it) },
                    ready = true,
                    selected = mode == PrepayMode.REDUCE_TENURE,
                    currencyCode = "INR",
                    onClick = {},
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                )
            }
        }
    }
}
