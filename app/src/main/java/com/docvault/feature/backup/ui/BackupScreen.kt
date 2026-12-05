package com.docvault.feature.backup.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.docvault.R
import com.docvault.core.designsystem.component.DocVaultTopBar
import com.docvault.core.designsystem.component.rememberDocVaultTopBarScrollBehavior
import com.docvault.core.util.DateFormatting
import com.docvault.feature.backup.domain.BackupJob
import com.docvault.feature.backup.domain.BackupOperation

/** MIME type for the "create document" picker (a .dvbak file has no registered type). */
private const val BACKUP_MIME_TYPE = "application/octet-stream"

/**
 * Backup & restore (section 7): create a backup file anywhere the system picker offers
 * (Downloads, SD card, USB drive), or restore one. Both run in the background with progress.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BackupScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: BackupViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val createFile = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(BACKUP_MIME_TYPE)) {
        viewModel.onBackupTargetPicked(it)
    }
    // Any type: file managers report .dvbak as octet-stream, zip or nothing at all.
    val openFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) {
        viewModel.onRestoreSourcePicked(it)
    }

    val scrollBehavior = rememberDocVaultTopBarScrollBehavior()
    Scaffold(
        modifier = modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            DocVaultTopBar(
                title = stringResource(R.string.backup_title),
                scrollBehavior = scrollBehavior,
                onBack = onBack,
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(stringResource(R.string.backup_intro), style = MaterialTheme.typography.bodyMedium)

            LastBackupCard(lastBackup = state.lastBackupAt?.let(DateFormatting::format))

            state.running?.let { RunningJob(it) }

            Button(
                onClick = { createFile.launch(viewModel.suggestedFileName()) },
                enabled = state.canStart,
                modifier = Modifier.fillMaxWidth(),
            ) { Text(stringResource(R.string.backup_create)) }
            OutlinedButton(
                onClick = { openFile.launch(arrayOf("*/*")) },
                enabled = state.canStart,
                modifier = Modifier.fillMaxWidth(),
            ) { Text(stringResource(R.string.backup_restore)) }

            Row(verticalAlignment = Alignment.Top) {
                Icon(
                    imageVector = Icons.Outlined.Info,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(end = 12.dp),
                )
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.backup_hint_contents),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = stringResource(R.string.backup_hint_new_phone),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }

    when (val dialog = state.dialog) {
        is BackupDialog.ExportOptions -> ExportOptionsDialog(
            onConfirm = viewModel::onExportConfirmed,
            onDismiss = viewModel::onExportCancelled,
        )
        is BackupDialog.RestorePassword -> RestorePasswordDialog(
            wrongPassword = dialog.wrongPassword,
            onConfirm = viewModel::onRestorePasswordEntered,
            onDismiss = viewModel::onDialogDismissed,
        )
        is BackupDialog.RestoreConfirm -> RestoreConfirmDialog(
            summary = dialog.summary,
            defaultMode = dialog.defaultMode,
            onConfirm = viewModel::onRestoreConfirmed,
            onDismiss = viewModel::onDialogDismissed,
        )
        is BackupDialog.Error -> MessageDialog(
            title = stringResource(R.string.restore_failed_title),
            text = stringResource(dialog.error.messageRes()),
            onDismiss = viewModel::onDialogDismissed,
        )
        null -> Unit
    }
    if (state.checking) CheckingDialog()

    state.finished?.let { job ->
        LaunchedEffect(job.id) { viewModel.onResultShown() }
        ResultDialog(job = job, onDismiss = viewModel::onResultDismissed)
    }
}

@Composable
private fun LastBackupCard(lastBackup: String?) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(stringResource(R.string.backup_last_label), style = MaterialTheme.typography.labelLarge)
            Text(
                text = lastBackup ?: stringResource(R.string.backup_last_never),
                style = MaterialTheme.typography.bodyLarge,
            )
        }
    }
}

@Composable
private fun RunningJob(job: BackupJob.Running) {
    val label = stringResource(
        if (job.operation == BackupOperation.BACKUP) R.string.backup_progress_backing_up else R.string.backup_progress_restoring,
    )
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val percent = job.progress?.let { (it * 100).toInt() }
        Text(
            text = if (percent != null) stringResource(R.string.backup_progress_percent, label, percent) else label,
            style = MaterialTheme.typography.bodyMedium,
        )
        val progress = job.progress
        if (progress != null) {
            LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
        } else {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }
    }
}
