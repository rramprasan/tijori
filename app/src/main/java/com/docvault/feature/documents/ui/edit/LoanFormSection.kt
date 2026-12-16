package com.docvault.feature.documents.ui.edit

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import com.docvault.R
import com.docvault.core.designsystem.Dimens
import com.docvault.core.designsystem.PreviewSurface
import com.docvault.core.designsystem.ThemePreviews
import com.docvault.core.designsystem.component.AnimatedSupportingText
import com.docvault.core.designsystem.component.DateField
import com.docvault.core.designsystem.component.DocVaultFilterChip
import com.docvault.core.designsystem.component.LedgerInset
import com.docvault.core.designsystem.component.LedgerSection
import com.docvault.core.designsystem.component.LedgerSwitchRow
import com.docvault.core.designsystem.component.ledgerFieldColors
import com.docvault.core.designsystem.tabularNumbers
import com.docvault.core.util.DateFormatting
import com.docvault.core.util.Money
import com.docvault.feature.categories.domain.Category
import com.docvault.feature.money.domain.LoanSchedule
import com.docvault.feature.money.domain.LoanType
import com.docvault.feature.money.ui.AccountChips
import com.docvault.feature.money.ui.FieldTitle
import com.docvault.feature.money.ui.FormError
import com.docvault.feature.money.ui.MoneyText
import com.docvault.feature.money.ui.PaidWithOption
import com.docvault.feature.money.ui.RemindChips
import com.docvault.feature.money.ui.labelRes
import com.docvault.feature.money.ui.rememberChipRowState
import java.time.LocalDate

private val ChipsPadding = PaddingValues(horizontal = LedgerInset)
private val Inset = Modifier.padding(horizontal = LedgerInset)

/**
 * The "Loan" group of Add / Edit (section 17 part C), shown instead of the dates and the amount
 * when the Loans category is chosen and Money is on: type, amount borrowed, rate, tenure, first
 * EMI and the EMI worked out from them as they are typed, or the bank's own. Left empty, the
 * document is kept without a loan.
 */
@Composable
internal fun LoanFormSection(
    state: DocumentEditUiState,
    onLoanChange: ((LoanForm) -> LoanForm) -> Unit,
    onPickAccount: (PaidWithOption) -> Unit,
    onAddAccount: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val form = state.form.loan
    val errors = state.errors.loan
    val symbol = remember(form.currencyCode) { Money.currencyOrNull(form.currencyCode)?.symbol ?: form.currencyCode }

    LedgerSection(title = stringResource(R.string.loan_group), modifier = modifier) {
        if (state.storedLoan == null) {
            Text(
                stringResource(R.string.loan_group_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Inset,
            )
        }
        LazyRow(
            state = rememberChipRowState(LoanType.entries.indexOf(form.type)),
            contentPadding = ChipsPadding,
            horizontalArrangement = Arrangement.spacedBy(Dimens.space8),
        ) {
            items(LoanType.entries, key = { it.name }) { type ->
                DocVaultFilterChip(
                    selected = form.type == type,
                    onClick = { onLoanChange { it.copy(type = type) } },
                    label = stringResource(type.labelRes()),
                )
            }
        }
        NumberField(
            value = form.principal,
            onValueChange = { value -> onLoanChange { it.copy(principal = value) } },
            label = stringResource(R.string.loan_field_principal),
            error = stringResource(R.string.money_amount_error).takeIf { errors.principal },
            prefix = symbol,
        )
        NumberField(
            value = form.rate,
            onValueChange = { value -> onLoanChange { it.copy(rate = value) } },
            label = stringResource(R.string.loan_field_rate),
            error = stringResource(R.string.loan_error_rate).takeIf { errors.rate },
            hint = stringResource(R.string.loan_field_rate_hint),
            suffix = "%",
        )
        Row(horizontalArrangement = Arrangement.spacedBy(Dimens.space8)) {
            NumberField(
                value = form.years,
                onValueChange = { value -> onLoanChange { it.copy(years = value) } },
                label = stringResource(R.string.loan_field_years),
                isError = errors.tenure,
                whole = true,
                modifier = Modifier.weight(1f),
            )
            NumberField(
                value = form.months,
                onValueChange = { value -> onLoanChange { it.copy(months = value) } },
                label = stringResource(R.string.loan_field_months),
                isError = errors.tenure,
                whole = true,
                modifier = Modifier.weight(1f),
            )
        }
        if (errors.tenure) ErrorLine(R.string.loan_error_tenure)
        DateField(
            label = stringResource(R.string.loan_field_first_emi),
            date = form.firstEmi,
            onDateChange = { date -> onLoanChange { it.withFirstEmi(date) } },
            ledger = true,
            modifier = Modifier.fillMaxWidth(),
        )
        if (errors.firstEmi) ErrorLine(R.string.loan_error_first_emi)
        if (form.canBeLastDay) {
            LedgerSwitchRow(
                title = stringResource(R.string.bills_last_day),
                icon = painterResource(R.drawable.ic_money_repeat),
                checked = form.dueDay == LoanForm.LAST_DAY,
                onCheckedChange = { on ->
                    onLoanChange { it.copy(dueDay = if (on) LoanForm.LAST_DAY else it.firstEmi?.dayOfMonth ?: it.dueDay) }
                },
                modifier = Inset,
            )
        }

        LedgerSwitchRow(
            title = stringResource(R.string.loan_own_emi),
            icon = painterResource(R.drawable.ic_money_bank),
            summary = stringResource(R.string.loan_own_emi_hint),
            checked = form.ownEmi,
            onCheckedChange = { on ->
                onLoanChange { current ->
                    // Starts from the worked-out EMI: the bank's is usually a few rupees off.
                    val start = current.workedOutEmiMinor?.let { Money.toInput(it, current.currencyCode) }.orEmpty()
                    current.copy(ownEmi = on, emi = if (on) start else "")
                }
            },
            modifier = Inset,
        )
        if (form.ownEmi) {
            NumberField(
                value = form.emi,
                onValueChange = { value -> onLoanChange { it.copy(emi = value) } },
                label = stringResource(R.string.loan_field_emi),
                error = when {
                    errors.emi -> stringResource(R.string.money_amount_error)
                    errors.emiTooLow -> stringResource(R.string.loan_error_emi_low)
                    else -> null
                },
                prefix = symbol,
            )
        }
        LoanOutcome(state)

        LedgerSwitchRow(
            title = stringResource(R.string.bills_auto_debit),
            icon = painterResource(R.drawable.ic_money_repeat),
            summary = stringResource(R.string.bills_auto_debit_hint),
            checked = form.autoDebit,
            onCheckedChange = { on -> onLoanChange { it.copy(autoDebit = on) } },
            modifier = Inset,
        )
        Column(
            modifier = Modifier.padding(vertical = Dimens.space8),
            verticalArrangement = Arrangement.spacedBy(Dimens.space12),
        ) {
            // An auto-debit has its own notice the day before (D165).
            if (!form.autoDebit) {
                RemindChips(
                    selected = form.remindDaysBefore,
                    defaultDays = state.defaultRemindDays,
                    contentPadding = ChipsPadding,
                    onPick = { days -> onLoanChange { it.copy(remindDaysBefore = days) } },
                )
            }
            AccountChips(
                title = stringResource(R.string.loan_paid_from),
                paidWith = state.paidWith,
                selectedId = form.accountId,
                onPick = onPickAccount,
                onAdd = onAddAccount,
                contentPadding = ChipsPadding,
            )
        }
    }
}

/** What the fields lead to: the EMI, when it ends and its interest, and which EMIs count as paid. */
@Composable
private fun LoanOutcome(state: DocumentEditUiState) {
    val form = state.form.loan
    val emi = form.emiMinor ?: return
    val today = LocalDate.now()
    Column(
        modifier = Inset.padding(vertical = Dimens.space8).semantics { liveRegion = LiveRegionMode.Polite },
        verticalArrangement = Arrangement.spacedBy(Dimens.space4),
    ) {
        if (!form.ownEmi) {
            FieldTitle(stringResource(R.string.loan_field_emi))
            Text(
                stringResource(R.string.loan_emi_a_month, MoneyText.amount(emi, form.currencyCode)),
                style = MaterialTheme.typography.headlineSmall.tabularNumbers(),
            )
        }
        val loan = remember(form, state.storedLoan, today) {
            form.toLoan(documentId = 0, stored = state.storedLoan?.loan, today = today)
        } ?: return@Column
        // Without what happened later: these fields are how the loan started.
        val plan = remember(loan) { LoanSchedule.of(loan.copy(closedOn = null), emptyList()) }
        val last = plan.installments.lastOrNull()
        if (plan.neverEnds || last == null) return@Column
        Text(
            stringResource(
                R.string.loan_outcome,
                MoneyText.shortMonth(last.dueDate),
                MoneyText.amount(plan.totalInterestMinor, form.currencyCode),
            ),
            style = MaterialTheme.typography.bodyMedium.tabularNumbers(),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        val paidBefore = plan.installments.count { it.dueDate < loan.trackedFrom }
        if (paidBefore > 0) {
            Text(
                pluralStringResource(R.plurals.loan_paid_before, paidBefore, paidBefore, DateFormatting.format(loan.trackedFrom)),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ErrorLine(@StringRes text: Int) {
    Column(Inset) { FormError(stringResource(text)) }
}

@Composable
private fun NumberField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    error: String? = null,
    isError: Boolean = error != null,
    hint: String? = null,
    prefix: String? = null,
    suffix: String? = null,
    whole: Boolean = false,
) {
    val below = error ?: hint
    TextField(
        value = value,
        onValueChange = { typed -> onValueChange(typed.filter { it.isDigit() || (!whole && (it == '.' || it == ',')) }.take(MAX_LENGTH)) },
        label = { Text(label) },
        prefix = prefix?.let { { Text(it) } },
        suffix = suffix?.let { { Text(it) } },
        isError = isError,
        supportingText = below?.let { { AnimatedSupportingText(it) } },
        singleLine = true,
        textStyle = MaterialTheme.typography.bodyLarge.tabularNumbers(),
        keyboardOptions = KeyboardOptions(
            keyboardType = if (whole) KeyboardType.Number else KeyboardType.Decimal,
            imeAction = ImeAction.Next,
        ),
        colors = ledgerFieldColors(),
        modifier = modifier.fillMaxWidth(),
    )
}

/** Enough for any loan, with its separators. */
private const val MAX_LENGTH = 18

@ThemePreviews
@Composable
private fun LoanFormSectionPreview() {
    PreviewSurface {
        LoanFormSection(
            state = DocumentEditUiState(
                moneyEnabled = true,
                categories = listOf(Category(id = 1, name = "Loans", iconKey = "bank", colorHex = "#3949AB", systemKey = Category.LOANS_KEY)),
                form = DocumentForm(
                    categoryId = 1,
                    loan = LoanForm(
                        currencyCode = "INR",
                        principal = "3000000",
                        rate = "8.5",
                        years = "20",
                        firstEmi = LocalDate.of(2025, 1, 5),
                        dueDay = 5,
                    ),
                ),
            ),
            onLoanChange = {},
            onPickAccount = {},
            onAddAccount = {},
            modifier = Modifier.padding(Dimens.screenPadding),
        )
    }
}
