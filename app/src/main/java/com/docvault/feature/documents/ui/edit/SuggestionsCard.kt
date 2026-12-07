package com.docvault.feature.documents.ui.edit

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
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
import com.docvault.core.designsystem.component.GroupedSection
import com.docvault.core.designsystem.pressScale
import com.docvault.core.ocr.TextSuggestions
import com.docvault.core.util.DateFormatting
import com.docvault.core.util.Money
import com.docvault.feature.documents.ui.CategoryFieldLabels
import java.time.LocalDate

/**
 * "Found in your file" (section 12, D98): what the text of the newly added files suggests, as chips
 * named like the form's fields ("Renewal date: 12 Mar 2027"). Tapping a chip fills that field and the
 * chip goes away; "Fill all" takes them all; the close button hides the card for this form.
 * Nothing is filled without a tap. While text is being read, a thin progress line says so.
 */
@OptIn(ExperimentalLayoutApi::class)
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
        GroupedSection(padded = true, modifier = Modifier.padding(horizontal = Dimens.screenPadding)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    painter = painterResource(R.drawable.ic_auto_awesome),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = Dimens.space12)
                        .semantics { liveRegion = LiveRegionMode.Polite },
                ) {
                    Text(
                        text = stringResource(if (fields.isEmpty()) R.string.edit_suggestions_reading else R.string.edit_suggestions_title),
                        style = MaterialTheme.typography.titleSmall,
                    )
                    if (fields.isNotEmpty()) {
                        Text(
                            text = stringResource(R.string.edit_suggestions_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (fields.size >= 2) {
                    TextButton(onClick = onApplyAll) { Text(stringResource(R.string.edit_suggestions_fill_all)) }
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.edit_suggestions_dismiss))
                }
            }
            if (state.readingText) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
            if (fields.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(Dimens.space8),
                    verticalArrangement = Arrangement.spacedBy(Dimens.space4),
                ) {
                    fields.forEach { field ->
                        SuggestionChip(
                            label = suggestionLabel(field, state.form.categoryId),
                            value = suggestionValue(field, state),
                            onClick = { onApply(field) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SuggestionChip(label: String, value: String, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val description = stringResource(R.string.edit_suggestion_cd, label, value)
    AssistChip(
        onClick = onClick,
        interactionSource = interaction,
        label = {
            Text(
                text = stringResource(R.string.edit_suggestion_chip, label, value),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        colors = AssistChipDefaults.assistChipColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        modifier = Modifier
            .pressScale(interaction)
            .semantics { contentDescription = description },
    )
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
