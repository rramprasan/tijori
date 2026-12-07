package com.docvault.feature.backup.ui

import androidx.compose.runtime.getValue
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import com.docvault.core.designsystem.component.RollingNumber
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.docvault.R
import com.docvault.core.designsystem.Dimens
import com.docvault.core.designsystem.PreviewSurface
import com.docvault.core.designsystem.ThemePreviews
import com.docvault.core.designsystem.component.GroupNote
import com.docvault.core.designsystem.component.painterOf
import com.docvault.core.designsystem.numeralLarge
import com.docvault.core.designsystem.tabularNumbers
import com.docvault.core.designsystem.component.DocVaultTopBar
import com.docvault.core.designsystem.component.rememberDocVaultTopBarScrollBehavior
import com.docvault.core.util.DateFormatting
import com.docvault.feature.backup.domain.BackupJob
import com.docvault.feature.backup.domain.BackupOperation
import com.docvault.feature.cards.ui.rememberCardAuthenticator
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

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
    // Full card numbers go into a password backup only after a fingerprint or PIN (section 13).
    val cardAuth = rememberCardAuthenticator(R.string.backup_cards_auth_title)
    LaunchedEffect(viewModel, cardAuth) {
        viewModel.events.collect { event ->
            when (event) {
                BackupEvent.UnlockCards -> cardAuth.authenticate(
                    onSuccess = { viewModel.onCardsUnlocked() },
                    onFailure = { viewModel.onCardsUnlockFailed() },
                    onCancel = viewModel::onCardsUnlockCancelled,
                )
                BackupEvent.ConfirmCredential -> cardAuth.confirmCredential(
                    onSuccess = { viewModel.onCardsUnlocked(afterCredential = true) },
                    onFailure = { viewModel.onCardsUnlockFailed() },
                    onCancel = viewModel::onCardsUnlockCancelled,
                )
            }
        }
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
                .padding(horizontal = Dimens.screenPadding, vertical = Dimens.space8),
            verticalArrangement = Arrangement.spacedBy(Dimens.sectionGap),
        ) {
            Text(
                text = stringResource(R.string.backup_intro),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = Dimens.space4),
            )
            BackupHeroCard(
                lastBackupAt = state.lastBackupAt,
                running = state.running,
                canStart = state.canStart,
                onCreate = { createFile.launch(viewModel.suggestedFileName()) },
                onRestore = { openFile.launch(arrayOf("*/*")) },
            )
            Column(verticalArrangement = Arrangement.spacedBy(Dimens.space12)) {
                GroupNote(text = stringResource(R.string.backup_hint_contents), icon = painterOf(Icons.Outlined.Info))
                GroupNote(text = stringResource(R.string.backup_hint_new_phone), icon = painterOf(Icons.Outlined.Info))
            }
        }
    }

    when (val dialog = state.dialog) {
        is BackupDialog.ExportOptions -> ExportOptionsDialog(
            onConfirm = viewModel::onExportConfirmed,
            onDismiss = viewModel::onExportCancelled,
            unlockingCards = dialog.unlockingCards,
            cardsUnlockFailed = dialog.cardsUnlockFailed,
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

/**
 * The backup status as one hero card (section 11, group B): "Last backup" with the days since in
 * big Fraunces numerals ("3 days ago", "Today", or "No backup yet"), the date, the running job's
 * progress, and the two actions.
 */
@Composable
private fun BackupHeroCard(
    lastBackupAt: Instant?,
    running: BackupJob.Running?,
    canStart: Boolean,
    onCreate: () -> Unit,
    onRestore: () -> Unit,
    today: LocalDate = LocalDate.now(),
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .padding(Dimens.space24),
        verticalArrangement = Arrangement.spacedBy(Dimens.space16),
    ) {
        LastBackupSummary(lastBackupAt, today)
        running?.let { RunningJob(it) }
        Column(verticalArrangement = Arrangement.spacedBy(Dimens.space8)) {
            Button(
                onClick = onCreate,
                enabled = canStart,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp),
            ) { Text(stringResource(R.string.backup_create), style = MaterialTheme.typography.titleMedium) }
            OutlinedButton(
                onClick = onRestore,
                enabled = canStart,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp),
            ) { Text(stringResource(R.string.backup_restore), style = MaterialTheme.typography.titleMedium) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LastBackupSummary(lastBackupAt: Instant?, today: LocalDate) {
    Column(
        modifier = Modifier.semantics(mergeDescendants = true) {},
        verticalArrangement = Arrangement.spacedBy(Dimens.space4),
    ) {
        Text(
            text = stringResource(R.string.backup_last_label),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (lastBackupAt == null) {
            Text(stringResource(R.string.settings_last_backup_never), style = MaterialTheme.typography.headlineMedium)
            return@Column
        }
        val date = lastBackupAt.atZone(ZoneId.systemDefault()).toLocalDate()
        val days = ChronoUnit.DAYS.between(date, today).coerceAtLeast(0).toInt()
        if (days == 0) {
            Text(stringResource(R.string.backup_last_today), style = MaterialTheme.typography.headlineMedium)
        } else {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(Dimens.space8),
                itemVerticalAlignment = Alignment.Bottom,
            ) {
                RollingNumber(value = days, style = MaterialTheme.typography.numeralLarge)
                Text(
                    text = pluralStringResource(R.plurals.backup_days_ago, days),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(bottom = Dimens.space8),
                )
            }
        }
        Text(
            text = DateFormatting.format(date),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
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
            style = MaterialTheme.typography.bodyMedium.tabularNumbers(),
        )
        val progress = job.progress
        if (progress != null) {
            LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
        } else {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }
    }
}

@ThemePreviews
@Composable
private fun BackupHeroCardPreview() {
    PreviewSurface {
        Column(Modifier.padding(Dimens.screenPadding), verticalArrangement = Arrangement.spacedBy(Dimens.sectionGap)) {
            val today = LocalDate.of(2026, 12, 5)
            BackupHeroCard(
                lastBackupAt = today.minusDays(3).atStartOfDay(ZoneId.systemDefault()).toInstant(),
                running = null,
                canStart = true,
                onCreate = {},
                onRestore = {},
                today = today,
            )
            BackupHeroCard(lastBackupAt = null, running = null, canStart = true, onCreate = {}, onRestore = {}, today = today)
        }
    }
}
