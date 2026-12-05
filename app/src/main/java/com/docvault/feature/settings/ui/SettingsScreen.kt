package com.docvault.feature.settings.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.provider.Settings
import android.text.format.Formatter
import androidx.activity.compose.LocalActivity
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.docvault.BuildConfig
import com.docvault.R
import com.docvault.core.datastore.AppSettings
import com.docvault.core.datastore.ThemeMode
import com.docvault.core.designsystem.component.DocVaultTopBar
import com.docvault.core.designsystem.component.rememberDocVaultTopBarScrollBehavior
import com.docvault.core.designsystem.dynamicColorSupported
import com.docvault.core.util.DateFormatting
import com.docvault.feature.reminders.domain.ReminderDefaults
import com.docvault.feature.security.domain.LockTimeout
import com.docvault.feature.security.domain.SecuritySettings
import com.docvault.feature.security.ui.AuthResult
import com.docvault.feature.security.ui.BiometricAuth
import com.docvault.feature.settings.domain.StorageUsage
import kotlinx.coroutines.launch

/**
 * Settings tab: Appearance, Reminders, Documents (default currency), Security (section 6),
 * Backup (section 7), Storage and About (section 8).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onOpenBackup: () -> Unit,
    onOpenLicenses: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val appSettings by viewModel.settings.collectAsStateWithLifecycle()
    val security by viewModel.security.collectAsStateWithLifecycle()
    val backup by viewModel.backup.collectAsStateWithLifecycle()
    val storage by viewModel.storage.collectAsStateWithLifecycle()
    val activity = LocalActivity.current as? FragmentActivity
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var dialog by rememberSaveable { mutableStateOf<SettingsDialog?>(null) }
    var showNoScreenLockDialog by rememberSaveable { mutableStateOf(false) }
    var prompting by remember { mutableStateOf(false) }

    // Sizes change while away (documents added, thumbnails rendered): measure on every visit.
    LifecycleResumeEffect(viewModel) {
        viewModel.refreshStorage()
        onPauseOrDispose { }
    }
    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                SettingsEvent.ThumbnailsCleared ->
                    snackbarHostState.showSnackbar(context.getString(R.string.settings_thumbnails_cleared))
            }
        }
    }

    val promptTitle = stringResource(R.string.lock_confirm_title)
    val genericError = stringResource(R.string.lock_error_generic)

    /** Turning the lock on or off needs the user to prove it's them (and that the prompt works). */
    fun requestLockEnabled(enabled: Boolean) {
        if (activity == null || prompting) return
        if (!BiometricAuth.isAvailable(context) && BiometricAuth.hasNoScreenLock(context)) {
            showNoScreenLockDialog = true
            return
        }
        prompting = true
        viewModel.onAuthenticationStarted()
        BiometricAuth.authenticate(activity, promptTitle, subtitle = null) { result ->
            prompting = false
            viewModel.onAuthenticationFinished(result == AuthResult.Success)
            when (result) {
                AuthResult.Success -> viewModel.setLockEnabled(enabled)
                AuthResult.Cancelled -> Unit
                AuthResult.Unavailable -> showNoScreenLockDialog = true
                is AuthResult.Error -> scope.launch {
                    snackbarHostState.showSnackbar(result.message.ifBlank { genericError })
                }
            }
        }
    }

    val scrollBehavior = rememberDocVaultTopBarScrollBehavior()
    Scaffold(
        modifier = modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = { DocVaultTopBar(title = stringResource(R.string.settings_title), scrollBehavior = scrollBehavior) },
    ) { padding ->
        val current = security ?: return@Scaffold
        val prefs = appSettings ?: return@Scaffold
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState()),
        ) {
            AppearanceSection(
                settings = prefs,
                onThemeClick = { dialog = SettingsDialog.THEME },
                onDynamicColorChange = viewModel::setDynamicColor,
            )
            RemindersSection(
                settings = prefs,
                onDaysClick = { dialog = SettingsDialog.REMINDER_DAYS },
                onTimeClick = { dialog = SettingsDialog.REMINDER_TIME },
            )
            DocumentsSection(
                currency = prefs.defaultCurrency,
                deviceCurrency = viewModel.deviceCurrency,
                onCurrencyClick = { dialog = SettingsDialog.CURRENCY },
            )
            SecuritySection(
                settings = current,
                onLockChange = ::requestLockEnabled,
                onTimeoutClick = { dialog = SettingsDialog.LOCK_TIMEOUT },
                onHideInRecentsChange = viewModel::setHideInRecents,
            )
            backup?.let { state ->
                BackupSection(
                    state = state,
                    onOpenBackup = onOpenBackup,
                    onMonthlyReminderChange = viewModel::setMonthlyBackupReminder,
                )
            }
            StorageSection(usage = storage, onClearThumbnails = viewModel::clearThumbnailCache)
            AboutSection(
                onPrivacyClick = { dialog = SettingsDialog.PRIVACY },
                onLicensesClick = onOpenLicenses,
            )
        }
    }

    val close = { dialog = null }
    when (dialog) {
        SettingsDialog.THEME -> SingleChoiceDialog(
            title = stringResource(R.string.settings_theme),
            options = ThemeMode.entries,
            selected = appSettings?.themeMode ?: ThemeMode.SYSTEM,
            label = { stringResource(it.labelRes()) },
            onSelect = { mode ->
                close()
                viewModel.setThemeMode(mode)
            },
            onDismiss = close,
        )
        SettingsDialog.REMINDER_DAYS -> ReminderDaysDialog(
            selected = appSettings?.reminderDaysBefore.orEmpty(),
            onConfirm = { days ->
                close()
                viewModel.setReminderDaysBefore(days)
            },
            onDismiss = close,
        )
        SettingsDialog.REMINDER_TIME -> ReminderTimeDialog(
            initial = appSettings?.reminderTime ?: ReminderDefaults.CHECK_TIME,
            onConfirm = { time ->
                close()
                viewModel.setReminderTime(time)
            },
            onDismiss = close,
        )
        SettingsDialog.CURRENCY -> CurrencyDialog(
            selected = appSettings?.defaultCurrency,
            deviceCurrency = viewModel.deviceCurrency,
            onSelect = { code ->
                close()
                viewModel.setDefaultCurrency(code)
            },
            onDismiss = close,
        )
        SettingsDialog.LOCK_TIMEOUT -> SingleChoiceDialog(
            title = stringResource(R.string.settings_lock_after),
            options = LockTimeout.entries,
            selected = security?.lockTimeout ?: LockTimeout.DEFAULT,
            label = { stringResource(it.labelRes()) },
            onSelect = { timeout ->
                close()
                viewModel.setLockTimeout(timeout)
            },
            onDismiss = close,
        )
        SettingsDialog.PRIVACY -> PrivacyPolicyDialog(onDismiss = close)
        null -> Unit
    }
    if (showNoScreenLockDialog) {
        AlertDialog(
            onDismissRequest = { showNoScreenLockDialog = false },
            title = { Text(stringResource(R.string.settings_no_screen_lock_title)) },
            text = { Text(stringResource(R.string.settings_no_screen_lock_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showNoScreenLockDialog = false
                        try {
                            context.startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS))
                        } catch (_: ActivityNotFoundException) {
                            // Nothing to open on this device.
                        }
                    },
                ) { Text(stringResource(R.string.lock_open_security_settings)) }
            },
            dismissButton = {
                TextButton(onClick = { showNoScreenLockDialog = false }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
}

private enum class SettingsDialog { THEME, REMINDER_DAYS, REMINDER_TIME, CURRENCY, LOCK_TIMEOUT, PRIVACY }

@Composable
private fun AppearanceSection(
    settings: AppSettings,
    onThemeClick: () -> Unit,
    onDynamicColorChange: (Boolean) -> Unit,
) {
    SectionHeader(R.string.settings_section_appearance)
    ClickableRow(
        title = stringResource(R.string.settings_theme),
        summary = stringResource(settings.themeMode.labelRes()),
        onClick = onThemeClick,
    )
    if (dynamicColorSupported) {
        SwitchRow(
            title = stringResource(R.string.settings_dynamic_color),
            summary = stringResource(R.string.settings_dynamic_color_summary),
            checked = settings.dynamicColor,
            onCheckedChange = onDynamicColorChange,
        )
    }
}

@Composable
private fun RemindersSection(
    settings: AppSettings,
    onDaysClick: () -> Unit,
    onTimeClick: () -> Unit,
) {
    val context = LocalContext.current
    SectionHeader(R.string.settings_section_reminders)
    ClickableRow(
        title = stringResource(R.string.settings_reminder_days),
        summary = daysBeforeSummary(settings.reminderDaysBefore),
        onClick = onDaysClick,
    )
    ClickableRow(
        title = stringResource(R.string.settings_reminder_time),
        summary = formatTime(context, settings.reminderTime),
        onClick = onTimeClick,
    )
}

@Composable
private fun DocumentsSection(
    currency: String?,
    deviceCurrency: String,
    onCurrencyClick: () -> Unit,
) {
    SectionHeader(R.string.settings_section_documents)
    ClickableRow(
        title = stringResource(R.string.settings_currency),
        summary = currency ?: stringResource(R.string.settings_currency_device, deviceCurrency),
        onClick = onCurrencyClick,
    )
}

@Composable
private fun StorageSection(usage: StorageUsage?, onClearThumbnails: () -> Unit) {
    val context = LocalContext.current
    fun size(bytes: Long) = Formatter.formatShortFileSize(context, bytes)
    SectionHeader(R.string.settings_section_storage)
    ListItem(
        headlineContent = { Text(stringResource(R.string.settings_storage_used)) },
        supportingContent = {
            Text(
                if (usage == null) {
                    stringResource(R.string.settings_storage_measuring)
                } else {
                    stringResource(
                        R.string.settings_storage_summary,
                        size(usage.totalBytes),
                        size(usage.filesBytes),
                        size(usage.databaseBytes),
                        size(usage.thumbnailBytes),
                    )
                },
            )
        },
    )
    val canClear = (usage?.thumbnailBytes ?: 0L) > 0L
    ClickableRow(
        title = stringResource(R.string.settings_clear_thumbnails),
        summary = stringResource(R.string.settings_clear_thumbnails_summary),
        onClick = onClearThumbnails,
        enabled = canClear,
    )
}

@Composable
private fun AboutSection(onPrivacyClick: () -> Unit, onLicensesClick: () -> Unit) {
    SectionHeader(R.string.settings_section_about)
    ListItem(
        headlineContent = { Text(stringResource(R.string.app_name)) },
        supportingContent = { Text(stringResource(R.string.settings_version, BuildConfig.VERSION_NAME)) },
    )
    Row(
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_offline),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(end = 12.dp),
        )
        Text(
            text = stringResource(R.string.settings_offline_promise),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    ClickableRow(title = stringResource(R.string.settings_privacy_policy), summary = null, onClick = onPrivacyClick)
    ClickableRow(title = stringResource(R.string.licenses_title), summary = null, onClick = onLicensesClick)
}

@Composable
private fun ClickableRow(
    title: String,
    summary: String?,
    onClick: () -> Unit,
    enabled: Boolean = true,
) {
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = summary?.let { { Text(it) } },
        modifier = Modifier.clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        colors = if (enabled) {
            ListItemDefaults.colors()
        } else {
            ListItemDefaults.colors(
                headlineColor = MaterialTheme.colorScheme.onSurface.copy(alpha = DISABLED_ALPHA),
                supportingColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = DISABLED_ALPHA),
            )
        },
    )
}

@Composable
private fun SecuritySection(
    settings: SecuritySettings,
    onLockChange: (Boolean) -> Unit,
    onTimeoutClick: () -> Unit,
    onHideInRecentsChange: (Boolean) -> Unit,
) {
    SectionHeader(R.string.settings_section_security)
    SwitchRow(
        title = stringResource(R.string.settings_lock_app),
        summary = stringResource(R.string.settings_lock_app_summary),
        checked = settings.lockEnabled,
        onCheckedChange = onLockChange,
    )
    ClickableRow(
        title = stringResource(R.string.settings_lock_after),
        summary = stringResource(settings.lockTimeout.labelRes()),
        onClick = onTimeoutClick,
        enabled = settings.lockEnabled,
    )
    SwitchRow(
        title = stringResource(R.string.settings_hide_in_recents),
        summary = stringResource(R.string.settings_hide_in_recents_summary),
        checked = settings.hideInRecents,
        onCheckedChange = onHideInRecentsChange,
    )
    Row(
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(
            imageVector = Icons.Outlined.Lock,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(end = 12.dp),
        )
        Text(
            text = stringResource(R.string.settings_encryption_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun BackupSection(
    state: BackupSettingsState,
    onOpenBackup: () -> Unit,
    onMonthlyReminderChange: (Boolean) -> Unit,
) {
    SectionHeader(R.string.settings_section_backup)
    ListItem(
        headlineContent = { Text(stringResource(R.string.backup_title)) },
        supportingContent = {
            Text(
                state.lastBackupAt
                    ?.let { stringResource(R.string.settings_last_backup, DateFormatting.format(it)) }
                    ?: stringResource(R.string.settings_last_backup_never),
            )
        },
        modifier = Modifier.clickable(role = Role.Button, onClick = onOpenBackup),
    )
    SwitchRow(
        title = stringResource(R.string.settings_backup_reminder),
        summary = stringResource(R.string.settings_backup_reminder_summary),
        checked = state.monthlyReminder,
        onCheckedChange = onMonthlyReminderChange,
    )
}

@Composable
private fun SectionHeader(@StringRes title: Int) {
    Text(
        text = stringResource(title),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp),
    )
}

@Composable
private fun SwitchRow(
    title: String,
    summary: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = { Text(summary) },
        trailingContent = { Switch(checked = checked, onCheckedChange = null) },
        modifier = Modifier.toggleable(
            value = checked,
            role = Role.Switch,
            onValueChange = onCheckedChange,
        ),
    )
}

@StringRes
private fun LockTimeout.labelRes(): Int = when (this) {
    LockTimeout.IMMEDIATELY -> R.string.lock_timeout_immediately
    LockTimeout.ONE_MINUTE -> R.string.lock_timeout_1_min
    LockTimeout.FIVE_MINUTES -> R.string.lock_timeout_5_min
    LockTimeout.FIFTEEN_MINUTES -> R.string.lock_timeout_15_min
    LockTimeout.THIRTY_MINUTES -> R.string.lock_timeout_30_min
}

private const val DISABLED_ALPHA = 0.38f
