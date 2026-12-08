package com.docvault.feature.documents.ui.edit

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.docvault.R
import com.docvault.core.designsystem.Dimens
import com.docvault.core.designsystem.PreviewSurface
import com.docvault.core.designsystem.ThemePreviews
import com.docvault.core.designsystem.component.ExpandableContent
import com.docvault.core.designsystem.component.LedgerInset
import com.docvault.core.designsystem.component.LedgerSection
import com.docvault.core.ocr.TextSuggestions
import com.docvault.core.util.DateFormatting
import com.docvault.core.util.Money
import com.docvault.feature.documents.ui.CategoryFieldLabels
import java.time.LocalDate

/**
 * "Found in your file" (section 12, D98), as a ledger section (section 16): what the text of the
 * newly added files suggests, one line per field — its name over the value found ("Renewal date" /
 * "12 Mar 2027") and "Fill" at the end. Tapping a line fills that field and the line goes away;
 * "Fill all" takes them all; the close button hides the section for this form. Nothing is filled
 * without a tap. While text is being read, a thin progress line says so.
 */
@Composable
internal fun SuggestionsCard(
    state: DocumentEditUiState,
    onApply: (SuggestionField) -> Unit,
    onApplyAll: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val fields = state.visibleSuggestions
    val visible = !state.suggestionsDismissed && (state.readingText || fields.isNotEmpty())
    ExpandableContent(visible = visible, modifier = modifier) {
        LedgerSection(
            title = stringResource(R.string.edit_suggestions_title),
            actions = {
                if (fields.size >= 2) {
                    TextButton(onClick = onApplyAll) { Text(stringResource(R.string.edit_suggestions_fill_all)) }
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.edit_suggestions_dismiss))
                }
            },
        ) {
            Row(
                modifier = Modifier
                    .padding(horizontal = LedgerInset)
                    .padding(bottom = Dimens.space8)
                    .semantics { liveRegion = LiveRegionMode.Polite },
                verticalAlignment = Alignment.Top,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_auto_awesome),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = 1.dp, end = Dimens.space8).size(18.dp),
                )
                Text(
                    text = stringResource(if (fields.isEmpty()) R.string.edit_suggestions_reading else R.string.edit_suggestions_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (state.readingText) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = LedgerInset)
                        .padding(bottom = Dimens.space8),
                )
            }
            Column {
                fields.forEach { field ->
                    SuggestionLine(
                        label = suggestionLabel(field, state.form.categoryId),
                        value = suggestionValue(field, state),
                        onClick = { onApply(field) },
                    )
                }
                if (fields.isNotEmpty()) {
                    HorizontalDivider(thickness = Dimens.hairline, color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
        }
    }
}

/** One suggestion as a ledger line: a hairline above, the field's name over the value, "Fill". */
@Composable
private fun SuggestionLine(label: String, value: String, onClick: () -> Unit) {
    val description = stringResource(R.string.edit_suggestion_cd, label, value)
    Column {
        HorizontalDivider(thickness = Dimens.hairline, color = MaterialTheme.colorScheme.outlineVariant)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .clickable(role = Role.Button, onClick = onClick)
                .semantics(mergeDescendants = true) { contentDescription = description }
                .padding(horizontal = LedgerInset, vertical = Dimens.space8),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f).padding(end = Dimens.space12)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = value,
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = stringResource(R.string.edit_suggestion_fill),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

/** The field's name as the form shows it for the current category ("Renewal date", "Policy number"). */
@Composable
private fun suggestionLabel(field: SuggestionField, categoryId: Long?): String {
    val labels = CategoryFieldLabels.forCategory(categoryId)
    return stringResource(
        when (field) {
            SuggestionField.CATEGORY -> R.string.edit_suggestion_category
            SuggestionField.PERSON -> R.string.person_for
            SuggestionField.PROVIDER -> labels.provider
            SuggestionField.EXPIRY_DATE -> labels.expiryDate
            SuggestionField.ISSUE_DATE -> labels.issueDate
            SuggestionField.REFERENCE -> labels.reference
            SuggestionField.AMOUNT -> labels.amount
        },
    )
}

private fun suggestionValue(field: SuggestionField, state: DocumentEditUiState): String {
    val found = state.suggestions
    return when (field) {
        SuggestionField.CATEGORY -> state.categories.firstOrNull { it.id == found.categoryId }?.name.orEmpty()
        SuggestionField.PERSON -> state.people.firstOrNull { it.id == state.suggestedPersonId }?.name.orEmpty()
        SuggestionField.PROVIDER -> found.provider.orEmpty()
        SuggestionField.EXPIRY_DATE -> found.expiryDate?.let(DateFormatting::format).orEmpty()
        SuggestionField.ISSUE_DATE -> found.issueDate?.let(DateFormatting::format).orEmpty()
        SuggestionField.REFERENCE -> found.referenceNumber.orEmpty()
        SuggestionField.AMOUNT -> {
            val currency = found.currency ?: state.form.currency
            found.amount?.let { amount -> Money.parseToMinor(amount, currency)?.let { Money.format(it, currency) } ?: amount }.orEmpty()
        }
    }
}

@ThemePreviews
@Composable
private fun SuggestionsCardPreview() {
    PreviewSurface {
        SuggestionsCard(
            state = DocumentEditUiState(
                isLoading = false,
                form = DocumentForm(categoryId = 2L, currency = "INR"),
                suggestions = TextSuggestions(
                    expiryDate = LocalDate.of(2027, 3, 12),
                    issueDate = LocalDate.of(2026, 3, 13),
                    referenceNumber = "P/211114/01/2026/012345",
                    amount = "12450.00",
                    currency = "INR",
                    provider = "Star Health",
                ),
            ),
            onApply = {},
            onApplyAll = {},
            onDismiss = {},
            modifier = Modifier.padding(vertical = Dimens.space16),
        )
    }
}
