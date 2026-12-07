package com.docvault.feature.settings.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.provider.Settings
import android.text.format.Formatter
import androidx.activity.compose.LocalActivity
import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.List
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.docvault.BuildConfig
import com.docvault.R
import com.docvault.core.datastore.AppSettings
import com.docvault.core.datastore.ThemeMode
import com.docvault.core.designsystem.Dimens
import com.docvault.core.designsystem.PreviewSurface
import com.docvault.core.designsystem.ThemePreviews
import com.docvault.core.designsystem.component.DocVaultSnackbarHost
import com.docvault.core.designsystem.component.DocVaultTopBar
import com.docvault.core.designsystem.component.GroupInfoRow
import com.docvault.core.designsystem.component.GroupNote
import com.docvault.core.designsystem.component.GroupRow
import com.docvault.core.designsystem.component.GroupSwitchRow
import com.docvault.core.designsystem.component.GroupedSection
import com.docvault.core.designsystem.component.SingleChoiceSheet
import com.docvault.core.designsystem.component.SnackbarKind
import com.docvault.core.designsystem.component.painterOf
import com.docvault.core.designsystem.component.rememberDocVaultTopBarScrollBehavior
import com.docvault.core.designsystem.component.showSnackbar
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
 * Settings tab (section 11, group B): a header card, then rounded groups — Appearance, Security
 * (section 6), Reminders, Documents (default currency and storage), Backup (section 7) and
 * About (section 8). Each row has a tinted icon circle, its title and current value.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onOpenBackup: () -> Unit,
    onOpenLicenses: () -> Unit,
    onOpenPeople: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val peopleCount by viewModel.peopleCount.collectAsStateWithLifecycle()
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
                    snackbarHostState.showSnackbar(context.getString(R.string.settings_thumbnails_cleared), SnackbarKind.SUCCESS)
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
                    snackbarHostState.showSnackbar(result.message.ifBlank { genericError }, SnackbarKind.WARNING)
                }
            }
        }
    }

    val scrollBehavior = rememberDocVaultTopBarScrollBehavior()
    Scaffold(
        modifier = modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        snackbarHost = { DocVaultSnackbarHost(snackbarHostState) },
        topBar = { DocVaultTopBar(title = stringResource(R.string.settings_title), scrollBehavior = scrollBehavior) },
    ) { padding ->
        val current = security ?: return@Scaffold
        val prefs = appSettings ?: return@Scaffold
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Dimens.screenPadding, vertical = Dimens.space8),
            verticalArrangement = Arrangement.spacedBy(Dimens.sectionGap),
        ) {
            SettingsHeaderCard()
            AppearanceSection(
                settings = prefs,
                onThemeClick = { dialog = SettingsDialog.THEME },
                onDynamicColorChange = viewModel::setDynamicColor,
            )
            SecuritySection(
                settings = current,
                onLockChange = ::requestLockEnabled,
                onTimeoutClick = { dialog = SettingsDialog.LOCK_TIMEOUT },
                onHideInRecentsChange = viewModel::setHideInRecents,
            )
            RemindersSection(
                settings = prefs,
                onDaysClick = { dialog = SettingsDialog.REMINDER_DAYS },
                onTimeClick = { dialog = SettingsDialog.REMINDER_TIME },
                onCardBillClick = { dialog = SettingsDialog.CARD_BILL_DAYS },
            )
            DocumentsSection(
                peopleCount = peopleCount,
                onOpenPeople = onOpenPeople,
                currency = prefs.defaultCurrency,
                deviceCurrency = viewModel.deviceCurrency,
                onCurrencyClick = { dialog = SettingsDialog.CURRENCY },
                usage = storage,
                onClearThumbnails = viewModel::clearThumbnailCache,
            )
            backup?.let { state ->
                BackupSection(
                    state = state,
                    onOpenBackup = onOpenBackup,
                    onMonthlyReminderChange = viewModel::setMonthlyBackupReminder,
                )
            }
            AboutSection(
                onPrivacyClick = { dialog = SettingsDialog.PRIVACY },
                onLicensesClick = onOpenLicenses,
            )
        }
    }

    val close = { dialog = null }
    when (dialog) {
        SettingsDialog.THEME -> SingleChoiceSheet(
            title = stringResource(R.string.settings_theme),
            options = ThemeMode.entries,
            selected = appSettings?.themeMode ?: ThemeMode.SYSTEM,
            label = { stringResource(it.labelRes()) },
            onSelect = viewModel::setThemeMode,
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
        // Section 13: days before a credit card bill is due (3 / 5 / 7).
        SettingsDialog.CARD_BILL_DAYS -> SingleChoiceSheet(
            title = stringResource(R.string.settings_card_bill_title),
            options = ReminderDefaults.CARD_BILL_DAYS_CHOICES,
            selected = appSettings?.cardBillDaysBefore ?: ReminderDefaults.CARD_BILL_DAYS_BEFORE,
            label = { pluralStringResource(R.plurals.settings_card_bill_value, it, it) },
            onSelect = viewModel::setCardBillDaysBefore,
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
        SettingsDialog.LOCK_TIMEOUT -> SingleChoiceSheet(
            title = stringResource(R.string.settings_lock_after),
            options = LockTimeout.entries,
            selected = security?.lockTimeout ?: LockTimeout.DEFAULT,
            label = { stringResource(it.labelRes()) },
            onSelect = viewModel::setLockTimeout,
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

private enum class SettingsDialog { THEME, REMINDER_DAYS, REMINDER_TIME, CARD_BILL_DAYS, CURRENCY, LOCK_TIMEOUT, PRIVACY }

/** App icon, "Tijori" and "Offline · Encrypted · Version x" in quiet text, above the groups. */
@Composable
private fun SettingsHeaderCard() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .padding(Dimens.cardPadding)
            .semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(HeaderIconSize)
                .clip(MaterialTheme.shapes.medium)
                .background(colorResource(R.color.ic_launcher_background)),
            contentAlignment = Alignment.Center,
        ) {
            // The adaptive icon's foreground is drawn on a 108 dp canvas around a 72 dp visible area.
            Image(
                painter = painterResource(R.drawable.ic_launcher_foreground),
                contentDescription = null,
                modifier = Modifier.requiredSize(HeaderIconSize * 1.5f),
            )
        }
        Spacer(Modifier.width(Dimens.space16))
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(text = stringResource(R.string.app_name), style = MaterialTheme.typography.headlineSmall)
            Text(
                text = stringResource(R.string.settings_header_summary, BuildConfig.VERSION_NAME),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private val HeaderIconSize = 56.dp

@Composable
private fun AppearanceSection(
    settings: AppSettings,
    onThemeClick: () -> Unit,
    onDynamicColorChange: (Boolean) -> Unit,
) {
    GroupedSection(title = stringResource(R.string.settings_section_appearance)) {
        GroupRow(
            title = stringResource(R.string.settings_theme),
            icon = painterResource(R.drawable.ic_dark_mode),
            value = stringResource(settings.themeMode.labelRes()),
            onClick = onThemeClick,
        )
        if (dynamicColorSupported) {
            GroupSwitchRow(
                title = stringResource(R.string.settings_dynamic_color),
                icon = painterResource(R.drawable.ic_palette),
                value = stringResource(R.string.settings_dynamic_color_summary),
                checked = settings.dynamicColor,
                onCheckedChange = onDynamicColorChange,
            )
        }
    }
}

@Composable
private fun SecuritySection(
    settings: SecuritySettings,
    onLockChange: (Boolean) -> Unit,
    onTimeoutClick: () -> Unit,
    onHideInRecentsChange: (Boolean) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(Dimens.space12)) {
        GroupedSection(title = stringResource(R.string.settings_section_security)) {
            GroupSwitchRow(
                title = stringResource(R.string.settings_lock_app),
                icon = painterOf(Icons.Outlined.Lock),
                value = stringResource(R.string.settings_lock_app_summary),
                checked = settings.lockEnabled,
                onCheckedChange = onLockChange,
            )
            GroupRow(
                title = stringResource(R.string.settings_lock_after),
                icon = painterResource(R.drawable.ic_schedule),
                value = stringResource(settings.lockTimeout.labelRes()),
                onClick = onTimeoutClick,
                enabled = settings.lockEnabled,
            )
            GroupSwitchRow(
                title = stringResource(R.string.settings_hide_in_recents),
                icon = painterResource(R.drawable.ic_visibility_off),
                value = stringResource(R.string.settings_hide_in_recents_summary),
                checked = settings.hideInRecents,
                onCheckedChange = onHideInRecentsChange,
            )
        }
        GroupNote(text = stringResource(R.string.settings_encryption_note), icon = painterOf(Icons.Outlined.Lock))
    }
}

@Composable
private fun RemindersSection(
    settings: AppSettings,
    onDaysClick: () -> Unit,
    onTimeClick: () -> Unit,
    onCardBillClick: () -> Unit,
) {
    val context = LocalContext.current
    GroupedSection(title = stringResource(R.string.settings_section_reminders)) {
        GroupRow(
            title = stringResource(R.string.settings_reminder_days),
            icon = painterOf(Icons.Outlined.Notifications),
            value = daysBeforeSummary(settings.reminderDaysBefore),
            onClick = onDaysClick,
        )
        GroupRow(
            title = stringResource(R.string.settings_reminder_time),
            icon = painterResource(R.drawable.ic_schedule),
            value = formatTime(context, settings.reminderTime),
            onClick = onTimeClick,
        )
        GroupRow(
            title = stringResource(R.string.settings_card_bill_title),
            icon = painterResource(R.drawable.ic_category_card),
            value = pluralStringResource(R.plurals.settings_card_bill_value, settings.cardBillDaysBefore, settings.cardBillDaysBefore),
            onClick = onCardBillClick,
        )
    }
}

/** Family members (section 14), default currency and storage (used space, clear the thumbnail cache). */
@Composable
private fun DocumentsSection(
    peopleCount: Int?,
    onOpenPeople: () -> Unit,
    currency: String?,
    deviceCurrency: String,
    onCurrencyClick: () -> Unit,
    usage: StorageUsage?,
    onClearThumbnails: () -> Unit,
) {
    val context = LocalContext.current
    fun size(bytes: Long) = Formatter.formatShortFileSize(context, bytes)
    GroupedSection(title = stringResource(R.string.settings_section_documents)) {
        GroupRow(
            title = stringResource(R.string.settings_people),
            icon = painterResource(R.drawable.ic_group),
            value = when (peopleCount) {
                null -> null
                0 -> stringResource(R.string.settings_people_none)
                else -> pluralStringResource(R.plurals.settings_people_count, peopleCount, peopleCount)
            },
            onClick = onOpenPeople,
        )
        GroupRow(
            title = stringResource(R.string.settings_currency),
            icon = painterResource(R.drawable.ic_category_receipt),
            value = currency ?: stringResource(R.string.settings_currency_device, deviceCurrency),
            onClick = onCurrencyClick,
        )
        GroupInfoRow(
            title = stringResource(R.string.settings_storage_used),
            icon = painterResource(R.drawable.ic_folder_outlined),
            value = if (usage == null) {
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
        GroupRow(
            title = stringResource(R.string.settings_clear_thumbnails),
            icon = painterOf(Icons.Outlined.Delete),
            value = stringResource(R.string.settings_clear_thumbnails_summary),
            onClick = onClearThumbnails,
            enabled = (usage?.thumbnailBytes ?: 0L) > 0L,
            showChevron = false,
        )
    }
}

@Composable
private fun BackupSection(
    state: BackupSettingsState,
    onOpenBackup: () -> Unit,
    onMonthlyReminderChange: (Boolean) -> Unit,
) {
    GroupedSection(title = stringResource(R.string.settings_section_backup)) {
        GroupRow(
            title = stringResource(R.string.backup_title),
            icon = painterResource(R.drawable.ic_backup_restore),
            value = state.lastBackupAt
                ?.let { stringResource(R.string.settings_last_backup, DateFormatting.format(it)) }
                ?: stringResource(R.string.settings_last_backup_never),
            onClick = onOpenBackup,
        )
        GroupSwitchRow(
            title = stringResource(R.string.settings_backup_reminder),
            icon = painterOf(Icons.Outlined.DateRange),
            value = stringResource(R.string.settings_backup_reminder_summary),
            checked = state.monthlyReminder,
            onCheckedChange = onMonthlyReminderChange,
        )
    }
}

@Composable
private fun AboutSection(onPrivacyClick: () -> Unit, onLicensesClick: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(Dimens.space12)) {
        GroupedSection(title = stringResource(R.string.settings_section_about)) {
            GroupRow(
                title = stringResource(R.string.settings_privacy_policy),
                icon = painterResource(R.drawable.ic_category_shield),
                onClick = onPrivacyClick,
            )
            GroupRow(
                title = stringResource(R.string.licenses_title),
                icon = painterOf(Icons.AutoMirrored.Outlined.List),
                onClick = onLicensesClick,
            )
        }
        GroupNote(text = stringResource(R.string.settings_offline_promise), icon = painterResource(R.drawable.ic_offline))
    }
}

@StringRes
private fun LockTimeout.labelRes(): Int = when (this) {
    LockTimeout.IMMEDIATELY -> R.string.lock_timeout_immediately
    LockTimeout.ONE_MINUTE -> R.string.lock_timeout_1_min
    LockTimeout.FIVE_MINUTES -> R.string.lock_timeout_5_min
    LockTimeout.FIFTEEN_MINUTES -> R.string.lock_timeout_15_min
    LockTimeout.THIRTY_MINUTES -> R.string.lock_timeout_30_min
}

@ThemePreviews
@Composable
private fun SettingsHeaderCardPreview() {
    PreviewSurface {
        Column(Modifier.padding(Dimens.screenPadding), verticalArrangement = Arrangement.spacedBy(Dimens.sectionGap)) {
            SettingsHeaderCard()
            AboutSection(onPrivacyClick = {}, onLicensesClick = {})
        }
    }
}
