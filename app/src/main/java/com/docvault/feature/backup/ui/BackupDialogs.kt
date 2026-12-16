package com.docvault.feature.backup.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.docvault.R
import com.docvault.core.util.DateFormatting
import com.docvault.feature.backup.domain.BackupJob
import com.docvault.feature.backup.domain.BackupOperation
import com.docvault.feature.backup.domain.BackupResult
import com.docvault.feature.backup.domain.BackupSummary
import com.docvault.feature.backup.domain.RestoreMode

private const val MIN_PASSWORD_LENGTH = 6

/**
 * Optional backup password. On by default: the backup leaves the encrypted vault, so without a
 * password anyone who gets the file can read the documents. Passwords live in plain `remember`
 * state (not saved to the instance state bundle), so a rotation clears them.
 */
@Composable
internal fun ExportOptionsDialog(
    onConfirm: (password: String?) -> Unit,
    onDismiss: () -> Unit,
    /** Waiting for the fingerprint / PIN that lets card numbers into the backup (section 13). */
    unlockingCards: Boolean = false,
    cardsUnlockFailed: Boolean = false,
) {
    var usePassword by rememberSaveable { mutableStateOf(true) }
    var password by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var showPassword by rememberSaveable { mutableStateOf(false) }
    var submitted by remember { mutableStateOf(false) }

    val tooShort = password.length < MIN_PASSWORD_LENGTH
    val mismatch = password != confirm
    val valid = !usePassword || (!tooShort && !mismatch)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.backup_password_title)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .toggleable(value = usePassword, role = Role.Switch, onValueChange = { usePassword = it }),
                ) {
                    Text(stringResource(R.string.backup_password_use), modifier = Modifier.weight(1f))
                    Switch(checked = usePassword, onCheckedChange = null)
                }
                if (usePassword) {
                    val transformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation()
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text(stringResource(R.string.backup_password_label)) },
                        singleLine = true,
                        visualTransformation = transformation,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        isError = submitted && tooShort,
                        supportingText = if (submitted && tooShort) {
                            { Text(stringResource(R.string.backup_password_too_short, MIN_PASSWORD_LENGTH)) }
                        } else {
                            null
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = confirm,
                        onValueChange = { confirm = it },
                        label = { Text(stringResource(R.string.backup_password_confirm_label)) },
                        singleLine = true,
                        visualTransformation = transformation,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        isError = submitted && !tooShort && mismatch,
                        supportingText = if (submitted && !tooShort && mismatch) {
                            { Text(stringResource(R.string.backup_password_mismatch)) }
                        } else {
                            null
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    ShowPasswordRow(checked = showPassword, onCheckedChange = { showPassword = it })
                    Text(
                        text = stringResource(R.string.backup_password_warning),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                    if (cardsUnlockFailed) {
                        Text(
                            text = stringResource(R.string.backup_cards_auth_failed),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                } else {
                    Text(
                        text = stringResource(R.string.backup_password_none_warning),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = stringResource(R.string.backup_cards_without_password),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !unlockingCards,
                onClick = {
                    submitted = true
                    if (valid) onConfirm(if (usePassword) password else null)
                },
            ) { Text(stringResource(R.string.backup_password_start)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}

@Composable
internal fun RestorePasswordDialog(
    wrongPassword: Boolean,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var password by remember { mutableStateOf("") }
    var showPassword by rememberSaveable { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.restore_password_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.restore_password_body))
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text(stringResource(R.string.backup_password_label)) },
                    singleLine = true,
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    isError = wrongPassword,
                    supportingText = if (wrongPassword) {
                        { Text(stringResource(R.string.backup_error_wrong_password)) }
                    } else {
                        null
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                ShowPasswordRow(checked = showPassword, onCheckedChange = { showPassword = it })
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(password) }, enabled = password.isNotEmpty()) {
                Text(stringResource(R.string.restore_password_continue))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}

@Composable
private fun ShowPasswordRow(checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.toggleable(value = checked, role = Role.Checkbox, onValueChange = onCheckedChange),
    ) {
        Checkbox(checked = checked, onCheckedChange = null)
        Text(stringResource(R.string.backup_password_show), modifier = Modifier.padding(start = 8.dp))
    }
}

/** What the backup holds, and Merge (default when the app has documents) or Replace. */
@Composable
internal fun RestoreConfirmDialog(
    summary: BackupSummary,
    defaultMode: RestoreMode,
    onConfirm: (RestoreMode) -> Unit,
    onDismiss: () -> Unit,
) {
    var mode by rememberSaveable { mutableStateOf(defaultMode) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.restore_confirm_title)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(stringResource(R.string.restore_confirm_created, DateFormatting.format(summary.createdAt)))
                Text(
                    listOfNotNull(
                        documentsText(summary.documentCount),
                        filesText(summary.fileCount),
                        if (summary.transactionCount > 0) transactionsText(summary.transactionCount) else null,
                        if (summary.commitmentCount > 0) billsText(summary.commitmentCount) else null,
                        if (summary.loanCount > 0) loansText(summary.loanCount) else null,
                    ).joinToString(" · "),
                )
                Column(Modifier.selectableGroup()) {
                    ModeOption(
                        selected = mode == RestoreMode.MERGE,
                        title = stringResource(R.string.restore_mode_merge),
                        summary = stringResource(R.string.restore_mode_merge_summary),
                        onClick = { mode = RestoreMode.MERGE },
                    )
                    ModeOption(
                        selected = mode == RestoreMode.REPLACE,
                        title = stringResource(R.string.restore_mode_replace),
                        summary = stringResource(R.string.restore_mode_replace_summary),
                        onClick = { mode = RestoreMode.REPLACE },
                    )
                }
                if (mode == RestoreMode.REPLACE) {
                    Text(
                        text = stringResource(R.string.restore_mode_replace_warning),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(mode) },
                colors = if (mode == RestoreMode.REPLACE) {
                    ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                } else {
                    ButtonDefaults.textButtonColors()
                },
            ) { Text(stringResource(R.string.restore_confirm_action)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}

@Composable
private fun ModeOption(selected: Boolean, title: String, summary: String, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.Top,
        modifier = Modifier
            .fillMaxWidth()
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(vertical = 8.dp),
    ) {
        RadioButton(selected = selected, onClick = null)
        Column(Modifier.padding(start = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Shown while the picked file and its password are checked (can't be dismissed). */
@Composable
internal fun CheckingDialog() {
    AlertDialog(
        onDismissRequest = {},
        properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
        text = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator()
                Text(stringResource(R.string.restore_checking), modifier = Modifier.padding(start = 16.dp))
            }
        },
        confirmButton = {},
    )
}

@Composable
internal fun MessageDialog(title: String, text: String, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_ok)) }
        },
    )
}

/** Outcome of the backup / restore started on this screen. */
@Composable
internal fun ResultDialog(job: BackupJob, onDismiss: () -> Unit) {
    val backup = job.operation == BackupOperation.BACKUP
    when (job) {
        is BackupJob.Succeeded -> {
            val result = job.result
            val lines = buildList {
                if (backup) {
                    add(stringResource(R.string.backup_done_body, documentsText(result.documents), filesText(result.files)))
                    moneyText(result)?.let { add(stringResource(R.string.backup_done_money, it)) }
                    if (result.skippedFiles > 0) {
                        add(pluralStringResource(R.plurals.backup_done_skipped, result.skippedFiles, result.skippedFiles))
                    }
                    add(stringResource(R.string.backup_done_keep_safe))
                } else {
                    add(stringResource(R.string.restore_done_body, documentsText(result.documents), filesText(result.files)))
                    moneyText(result)?.let { add(stringResource(R.string.restore_done_money, it)) }
                    if (result.duplicates > 0) {
                        add(pluralStringResource(R.plurals.restore_done_duplicates, result.duplicates, result.duplicates))
                    }
                    if (result.skippedFiles > 0) {
                        add(pluralStringResource(R.plurals.restore_done_missing_files, result.skippedFiles, result.skippedFiles))
                    }
                }
            }
            MessageDialog(
                title = stringResource(if (backup) R.string.backup_notification_backup_done else R.string.backup_notification_restore_done),
                text = lines.joinToString("\n\n"),
                onDismiss = onDismiss,
            )
        }
        is BackupJob.Failed -> MessageDialog(
            title = stringResource(if (backup) R.string.backup_failed_title else R.string.restore_failed_title),
            text = stringResource(job.error.messageRes()),
            onDismiss = onDismiss,
        )
        is BackupJob.Running -> Unit
    }
}

@Composable
private fun documentsText(count: Int) = pluralStringResource(R.plurals.restore_confirm_documents, count, count)

@Composable
private fun filesText(count: Int) = pluralStringResource(R.plurals.restore_confirm_files, count, count)

@Composable
private fun transactionsText(count: Int) = pluralStringResource(R.plurals.restore_confirm_transactions, count, count)

@Composable
private fun billsText(count: Int) = pluralStringResource(R.plurals.restore_confirm_bills, count, count)

@Composable
private fun loansText(count: Int) = pluralStringResource(R.plurals.restore_confirm_loans, count, count)

/** "12 money entries, 3 bills and 1 loan", as many of them as there are, or null without any (section 17). */
@Composable
private fun moneyText(result: BackupResult): String? {
    val parts = listOfNotNull(
        if (result.transactions > 0) transactionsText(result.transactions) else null,
        if (result.commitments > 0) billsText(result.commitments) else null,
        if (result.loans > 0) loansText(result.loans) else null,
    )
    return when (parts.size) {
        0 -> null
        1 -> parts.first()
        else -> stringResource(R.string.restore_confirm_and, parts.dropLast(1).joinToString(", "), parts.last())
    }
}
