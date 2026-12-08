package com.docvault.feature.documents.ui.edit

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.isSensitiveData
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import com.docvault.R
import com.docvault.core.designsystem.Dimens
import com.docvault.core.designsystem.component.AnimatedSupportingText
import com.docvault.core.designsystem.component.DocVaultFilterChip
import com.docvault.core.designsystem.component.LedgerInset
import com.docvault.core.designsystem.component.LedgerSection
import com.docvault.core.designsystem.component.ledgerFieldColors
import com.docvault.core.util.CardNumberFormat
import com.docvault.feature.cards.domain.Card
import com.docvault.feature.cards.domain.CardNetwork
import com.docvault.feature.cards.domain.CardNumberState
import com.docvault.feature.cards.domain.CardType
import com.docvault.feature.cards.ui.CardTexts
import com.docvault.feature.cards.ui.cardDay

/**
 * The "Card" group of Add / Edit (section 13), a ledger section (section 16), shown instead of the dates when the Cards category
 * is chosen: number, expiry `MM / YY`, holder, type and network, and for credit cards the statement
 * and due days and the credit limit, plus the bank's helpline. Never asks for the CVV or PIN.
 *
 * The number field uses the number-password keyboard (keyboards don't learn or suggest it), groups
 * the digits as typed, is marked sensitive for autofill, and warns (without blocking) when the
 * Luhn check fails. When editing, it starts empty: leaving it empty keeps the stored number.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CardFormSection(
    state: DocumentEditUiState,
    onNumberChange: (String) -> Unit,
    onCardChange: ((CardForm) -> CardForm) -> Unit,
    modifier: Modifier = Modifier,
) {
    val card = state.form.card
    val errors = state.errors
    val network = state.cardNetwork
    val fieldModifier = Modifier.fillMaxWidth()
    val colors = ledgerFieldColors()

    LedgerSection(title = stringResource(R.string.card_group), modifier = modifier) {
        val stored = state.storedCard
        val numberHint = when {
            errors.cardNumberInvalid -> stringResource(R.string.card_error_number)
            state.cardNumberSuspicious -> stringResource(R.string.card_warning_luhn)
            !state.canKeepFullNumbers && state.cardNumber.length >= CardNumberFormat.MIN_LENGTH ->
                stringResource(R.string.card_no_lock_note)
            stored?.numberState == CardNumberState.NEEDS_REENTRY && state.cardNumber.isEmpty() ->
                stringResource(R.string.card_number_reenter_note)
            stored != null && state.cardNumber.isEmpty() -> stringResource(R.string.card_number_keep_hint, stored.last4)
            else -> stringResource(R.string.card_number_hint)
        }
        TextField(
            value = state.cardNumber,
            onValueChange = onNumberChange,
            label = { Text(stringResource(if (stored == null) R.string.card_field_number_required else R.string.card_field_number)) },
            isError = errors.cardNumberInvalid,
            supportingText = { AnimatedSupportingText(numberHint) },
            singleLine = true,
            visualTransformation = remember(network) { CardNumberTransformation(network) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword, imeAction = ImeAction.Next, autoCorrectEnabled = false),
            colors = colors,
            // Not offered to (or saved by) autofill services.
            modifier = fieldModifier.semantics { isSensitiveData = true },
        )
        Row(horizontalArrangement = Arrangement.spacedBy(Dimens.space8)) {
            TextField(
                value = card.expiry,
                onValueChange = { value -> onCardChange { it.copy(expiry = value.filter(Char::isDigit).take(4)) } },
                label = { Text(stringResource(R.string.card_field_expiry_required)) },
                placeholder = { Text(stringResource(R.string.card_field_expiry_placeholder)) },
                isError = errors.cardExpiryInvalid,
                supportingText = if (errors.cardExpiryInvalid) {
                    { AnimatedSupportingText(stringResource(R.string.card_error_expiry)) }
                } else {
                    null
                },
                singleLine = true,
                visualTransformation = ExpiryTransformation,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword, imeAction = ImeAction.Next),
                colors = colors,
                modifier = Modifier.weight(1f),
            )
        }
        TextField(
            value = card.holder,
            onValueChange = { value -> onCardChange { it.copy(holder = value) } },
            label = { Text(stringResource(R.string.card_field_holder)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, imeAction = ImeAction.Next),
            colors = colors,
            modifier = fieldModifier,
        )

        ChipGroup(label = stringResource(R.string.card_field_type)) {
            items(CardType.entries, key = { it.name }) { type ->
                DocVaultFilterChip(
                    selected = card.type == type,
                    onClick = { onCardChange { it.copy(type = type) } },
                    label = stringResource(CardTexts.typeRes(type)),
                    modifier = Modifier.heightIn(min = Dimens.minTouchTarget),
                )
            }
        }
        ChipGroup(label = stringResource(R.string.card_field_network)) {
            items(CardNetwork.entries, key = { it.name }) { option ->
                DocVaultFilterChip(
                    selected = network == option,
                    onClick = { onCardChange { it.copy(network = option) } },
                    label = stringResource(CardTexts.networkRes(option)),
                    modifier = Modifier.heightIn(min = Dimens.minTouchTarget),
                )
            }
        }

        if (card.type == CardType.CREDIT) {
            Row(horizontalArrangement = Arrangement.spacedBy(Dimens.space8)) {
                DayPicker(
                    label = stringResource(R.string.card_field_statement_day),
                    day = card.statementDay,
                    onPick = { day -> onCardChange { it.copy(statementDay = day) } },
                    modifier = Modifier.weight(1f),
                )
                DayPicker(
                    label = stringResource(R.string.card_field_due_day),
                    day = card.dueDay,
                    onPick = { day -> onCardChange { it.copy(dueDay = day) } },
                    modifier = Modifier.weight(1f),
                )
            }
            TextField(
                value = card.limit,
                onValueChange = { value -> onCardChange { it.copy(limit = value) } },
                label = { Text(stringResource(R.string.card_field_limit)) },
                suffix = { Text(state.form.currency) },
                isError = errors.cardLimitInvalid || errors.currencyInvalid,
                supportingText = if (errors.cardLimitInvalid || errors.currencyInvalid) {
                    { AnimatedSupportingText(stringResource(R.string.edit_error_amount)) }
                } else {
                    null
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
                colors = colors,
                modifier = fieldModifier,
            )
        }
        TextField(
            value = card.helpline,
            onValueChange = { value -> onCardChange { it.copy(helpline = value.take(MAX_PHONE_LENGTH)) } },
            label = { Text(stringResource(R.string.card_field_helpline)) },
            supportingText = { Text(stringResource(R.string.card_field_helpline_hint)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone, imeAction = ImeAction.Next),
            colors = colors,
            modifier = fieldModifier,
        )
    }
}

@Composable
private fun ChipGroup(label: String, content: androidx.compose.foundation.lazy.LazyListScope.() -> Unit) {
    Column(Modifier.padding(top = Dimens.space8), verticalArrangement = Arrangement.spacedBy(Dimens.space4)) {
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = LedgerInset),
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = LedgerInset),
            horizontalArrangement = Arrangement.spacedBy(Dimens.space8),
            content = content,
        )
    }
}

/** Days 1–28 and "Last day of month" (D116), or none. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DayPicker(label: String, day: Int?, onPick: (Int?) -> Unit, modifier: Modifier = Modifier) {
    var expanded by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }, modifier = modifier) {
        TextField(
            value = day?.let { cardDay(it) } ?: stringResource(R.string.card_day_none),
            onValueChange = {},
            readOnly = true,
            singleLine = true,
            label = { Text(label) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            colors = ledgerFieldColors(),
            modifier = Modifier.fillMaxWidth().menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable),
        )
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.card_day_none)) },
                onClick = {
                    onPick(null)
                    expanded = false
                },
            )
            Card.DAY_CHOICES.forEach { choice ->
                DropdownMenuItem(
                    text = { Text(cardDay(choice)) },
                    onClick = {
                        onPick(choice)
                        expanded = false
                    },
                )
            }
        }
    }
}

/** Shows typed digits in groups ("4111 1111 1111 1111"; Amex 4-6-5) without changing the value. */
private class CardNumberTransformation(private val network: CardNetwork?) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val digits = text.text
        val groups = CardNumberFormat.groups(network, digits.length)
        // Positions (in the digits) after which a space is shown.
        val breaks = groups.runningFold(0) { acc, size -> acc + size }.drop(1).filter { it < digits.length }
        val out = StringBuilder()
        digits.forEachIndexed { index, c ->
            if (index in breaks) out.append(' ')
            out.append(c)
        }
        val mapping = object : OffsetMapping {
            override fun originalToTransformed(offset: Int): Int = offset + breaks.count { it < offset }
            // The space for break i sits at transformed position breaks[i] + i.
            override fun transformedToOriginal(offset: Int): Int =
                (offset - breaks.withIndex().count { (i, b) -> b + i < offset }).coerceIn(0, digits.length)
        }
        return TransformedText(AnnotatedString(out.toString()), mapping)
    }

    override fun equals(other: Any?): Boolean = other is CardNumberTransformation && other.network == network
    override fun hashCode(): Int = network.hashCode()
}

/** "MMYY" shown as "MM / YY". */
private object ExpiryTransformation : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val raw = text.text
        val shown = if (raw.length > 2) raw.take(2) + " / " + raw.drop(2) else raw
        val mapping = object : OffsetMapping {
            override fun originalToTransformed(offset: Int): Int = if (offset > 2 && raw.length > 2) offset + 3 else offset
            override fun transformedToOriginal(offset: Int): Int = when {
                raw.length <= 2 -> offset.coerceAtMost(raw.length)
                offset <= 2 -> offset
                offset <= 5 -> 2
                else -> (offset - 3).coerceAtMost(raw.length)
            }
        }
        return TransformedText(AnnotatedString(shown), mapping)
    }
}

private const val MAX_PHONE_LENGTH = 20
