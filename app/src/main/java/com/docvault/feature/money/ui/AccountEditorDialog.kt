package com.docvault.feature.money.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import com.docvault.R
import com.docvault.core.designsystem.Dimens
import com.docvault.core.designsystem.PreviewSurface
import com.docvault.core.designsystem.ThemePreviews
import com.docvault.core.designsystem.component.DocVaultFilterChip

/**
 * Add or rename a "Paid with" label (D139): a name and, for a label of the user's own, its type
 * (bank account, UPI app or cash). A card label keeps its type; only its name changes.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AccountEditorDialog(
    draft: AccountDraft,
    onChange: ((AccountDraft) -> AccountDraft) -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (draft.isNew) R.string.money_account_add else R.string.money_account_edit)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Dimens.space12)) {
                OutlinedTextField(
                    value = draft.name,
                    onValueChange = { value -> onChange { it.copy(name = value) } },
                    label = { Text(stringResource(R.string.money_account_name)) },
                    placeholder = { Text(stringResource(R.string.money_account_name_hint)) },
                    singleLine = true,
                    isError = draft.error != null,
                    supportingText = draft.error?.let { error ->
                        {
                            Text(
                                stringResource(
                                    when (error) {
                                        AccountDraftError.NAME_BLANK -> R.string.money_account_error_blank
                                        AccountDraftError.NAME_TAKEN -> R.string.money_account_error_taken
                                    },
                                ),
                            )
                        }
                    },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
                )
                if (!draft.isCard) {
                    Text(stringResource(R.string.money_account_type), style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(Dimens.space8)) {
                        AccountTypes.userTypes.forEach { type ->
                            DocVaultFilterChip(
                                selected = draft.type == type,
                                onClick = { onChange { it.copy(type = type) } },
                                label = stringResource(AccountTypes.labelRes(type)),
                                leadingIcon = {
                                    Icon(
                                        painterResource(AccountTypes.iconRes(type)),
                                        contentDescription = null,
                                        modifier = Modifier.size(FilterChipDefaults.IconSize),
                                    )
                                },
                            )
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onSave) { Text(stringResource(R.string.action_save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

@ThemePreviews
@Composable
private fun AccountEditorDialogPreview() {
    PreviewSurface {
        AccountEditorDialog(draft = AccountDraft(name = "SBI savings"), onChange = {}, onSave = {}, onDismiss = {})
    }
}
