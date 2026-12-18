package com.docvault.feature.settings.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.provider.Settings
import android.text.format.Formatter
import androidx.activity.compose.LocalActivity
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.List
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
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
import com.docvault.core.designsystem.LocalBrandColors
import com.docvault.core.designsystem.LocalReducedMotion
import com.docvault.core.designsystem.PreviewSurface
import com.docvault.core.designsystem.ThemePreviews
import com.docvault.core.designsystem.component.DocVaultSnackbarHost
import com.docvault.core.designsystem.component.DocVaultTopBar
import com.docvault.core.designsystem.component.FadingText
import com.docvault.core.designsystem.component.LedgerFootnote
import com.docvault.core.designsystem.component.LedgerLabel
import com.docvault.core.designsystem.component.LedgerRow
import com.docvault.core.designsystem.component.LedgerSwitchRow
import com.docvault.core.designsystem.component.SingleChoiceSheet
import com.docvault.core.designsystem.component.SnackbarKind
import com.docvault.core.designsystem.component.painterOf
import com.docvault.core.designsystem.component.rememberDocVaultPinnedTopBarScrollBehavior
import com.docvault.core.designsystem.component.showSnackbar
import com.docvault.core.designsystem.dynamicColorSupported
import com.docvault.core.designsystem.urgencyColors
import com.docvault.core.util.DateFormatting
import com.docvault.feature.documents.domain.ExpiryUrgency
import com.docvault.feature.money.domain.Commitment
import com.docvault.feature.money.ui.remindDaysText
import com.docvault.feature.reminders.domain.ReminderDefaults
import com.docvault.feature.security.domain.LockTimeout
import com.docvault.feature.security.domain.SecuritySettings
import com.docvault.feature.security.ui.AuthResult
import com.docvault.feature.security.ui.BiometricAuth
import com.docvault.feature.settings.domain.StorageUsage
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.launch

/**
 * Settings tab (section 16, Ledger): a vault health check first (app lock, hidden from recent apps,
 * a backup in the last month — each problem with its fix right there), then plain rows on rules
 * under letter-spaced labels — Security, Reminders, Appearance, Documents, Backup, About — each with
 * a small icon and its current value, and a closing "encrypted on this phone" note.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onOpenBackup: () -> Unit,
    onOpenLicenses: () -> Unit,
    onOpenPeople: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenMoneyAccounts: () -> Unit = {},
    onOpenMoneyCategories: () -> Unit = {},
    onOpenBudgets: () -> Unit = {},
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val peopleCount by viewModel.peopleCount.collectAsStateWithLifecycle()
    val moneyCounts by viewModel.moneyCounts.collectAsStateWithLifecycle()
    val appSettings by viewModel.settings.collectAsStateWithLifecycle()
    val security by viewModel.security.collectAsStateWithLifecycle()
    val backup by viewModel.backup.collectAsStateWithLifecycle()
    val storage by viewModel.storage.collectAsStateWithLifecycle()
    val activity = LocalActivity.current as? FragmentActivity
    val context = LocalContext.current
    val resources = LocalResources.current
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
                    snackbarHostState.showSnackbar(resources.getString(R.string.settings_thumbnails_cleared), SnackbarKind.SUCCESS)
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

    val scrollBehavior = rememberDocVaultPinnedTopBarScrollBehavior()
    Scaffold(
        modifier = modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        snackbarHost = { DocVaultSnackbarHost(snackbarHostState) },
        topBar = { DocVaultTopBar(title = stringResource(R.string.settings_title), scrollBehavior = scrollBehavior, compact = true) },
    ) { padding ->
        val current = security ?: return@Scaffold
        val prefs = appSettings ?: return@Scaffold
        val today = remember { LocalDate.now() }
        val backupAge = backup?.let { backupAgeDays(it, today) }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Dimens.screenPadding)
                .padding(top = Dimens.space4, bottom = Dimens.space24),
        ) {
            backup?.let {
                VaultHealth(
                    lockEnabled = current.lockEnabled,
                    hiddenInRecents = current.hideInRecents,
                    backupAgeDays = backupAge,
                    onTurnOnLock = { requestLockEnabled(true) },
                    onHideInRecents = { viewModel.setHideInRecents(true) },
                    onBackUp = onOpenBackup,
                )
            }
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
            AppearanceSection(
                settings = prefs,
                onThemeClick = { dialog = SettingsDialog.THEME },
                onDynamicColorChange = viewModel::setDynamicColor,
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
            MoneySection(
                enabled = prefs.moneyEnabled,
                counts = moneyCounts,
                dueDaysBefore = prefs.moneyDueDaysBefore,
                onEnabledChange = viewModel::setMoneyEnabled,
                onDueDaysClick = { dialog = SettingsDialog.MONEY_DUE_DAYS },
                onOpenAccounts = onOpenMoneyAccounts,
                onOpenCategories = onOpenMoneyCategories,
                onOpenBudgets = onOpenBudgets,
            )
            backup?.let { state ->
                BackupSection(
                    state = state,
                    ageDays = backupAge,
                    onOpenBackup = onOpenBackup,
                    onMonthlyReminderChange = viewModel::setMonthlyBackupReminder,
                )
            }
            AboutSection(
                onPrivacyClick = { dialog = SettingsDialog.PRIVACY },
                onLicensesClick = onOpenLicenses,
            )
            LedgerFootnote(
                text = stringResource(R.string.settings_footnote),
                icon = painterOf(Icons.Outlined.Lock),
                modifier = Modifier.padding(top = Dimens.sectionGap),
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
        // Section 17: days before a bill is due, for the bills that don't set their own (D165).
        SettingsDialog.MONEY_DUE_DAYS -> SingleChoiceSheet(
            title = stringResource(R.string.settings_money_remind),
            options = Commitment.REMIND_DAYS_CHOICES,
            selected = appSettings?.moneyDueDaysBefore ?: Commitment.REMIND_DAYS_BEFORE,
            label = { remindDaysText(it) },
            onSelect = viewModel::setMoneyDueDaysBefore,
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
    val currencySwitch by viewModel.currencySwitch.collectAsStateWithLifecycle()
    currencySwitch?.let { switch ->
        AlertDialog(
            onDismissRequest = { viewModel.answerCurrencySwitch(relabel = false) },
            title = { Text(stringResource(R.string.settings_currency_entries_title, switch.to)) },
            text = {
                Text(pluralStringResource(R.plurals.settings_currency_entries_body, switch.entries, switch.entries, switch.from, switch.to))
            },
            confirmButton = {
                TextButton(onClick = { viewModel.answerCurrencySwitch(relabel = true) }) {
                    Text(stringResource(R.string.settings_currency_entries_change, switch.to))
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.answerCurrencySwitch(relabel = false) }) {
                    Text(stringResource(R.string.settings_currency_entries_keep, switch.from))
                }
            },
        )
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

private enum class SettingsDialog { THEME, REMINDER_DAYS, REMINDER_TIME, CARD_BILL_DAYS, MONEY_DUE_DAYS, CURRENCY, LOCK_TIMEOUT, PRIVACY }

/** A backup older than this many days is overdue (the monthly backup reminder's interval). */
internal const val BACKUP_OVERDUE_DAYS = 30L

/** Whole days since the last backup (0 = today); null when there has never been one. */
internal fun backupAgeDays(state: BackupSettingsState, today: LocalDate, zone: ZoneId = ZoneId.systemDefault()): Long? =
    state.lastBackupAt?.let { ChronoUnit.DAYS.between(it.atZone(zone).toLocalDate(), today).coerceAtLeast(0) }

/** True when there is no backup, or the last one is older than [BACKUP_OVERDUE_DAYS]. */
internal fun backupOverdue(ageDays: Long?): Boolean = ageDays == null || ageDays > BACKUP_OVERDUE_DAYS

/**
 * The vault health check (section 16): the three things that keep documents safe as a checklist on
 * a soft panel — the app lock, hiding Tijori from recent apps, and a backup in the last month.
 * The header says how it stands in words ("2 things to fix" / "Your vault is well protected") with
 * "1 of 3" in a small pill (orange while anything fails, blue once all pass) and a three-part meter
 * under it. A failing check gets an orange warning icon and its fix as a tonal button; a check that
 * passes stays quiet. Once all three pass, the list folds away and only the header and full meter
 * stay. The blue shield is the screen's one brand mark.
 */
@Composable
private fun VaultHealth(
    lockEnabled: Boolean,
    hiddenInRecents: Boolean,
    backupAgeDays: Long?,
    onTurnOnLock: () -> Unit,
    onHideInRecents: () -> Unit,
    onBackUp: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val backupOk = !backupOverdue(backupAgeDays)
    val passed = listOf(lockEnabled, hiddenInRecents, backupOk).count { it }
    val allGood = passed == HEALTH_CHECKS
    val warning = urgencyColors(ExpiryUrgency.WITHIN_7_DAYS)
    val scoreSpoken = stringResource(R.string.settings_health_score_spoken, passed, HEALTH_CHECKS)
    Column(
        modifier = modifier
            .padding(top = Dimens.space8)
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .padding(start = Dimens.cardPadding, end = Dimens.cardPadding, top = Dimens.cardPadding, bottom = Dimens.space8),
    ) {
        Row(
            modifier = Modifier.semantics(mergeDescendants = true) { heading() },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .background(LocalBrandColors.current.signatureSoft, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_category_shield),
                    contentDescription = null,
                    tint = LocalBrandColors.current.signature,
                    modifier = Modifier.size(22.dp),
                )
            }
            Column(
                modifier = Modifier.weight(1f).padding(start = Dimens.space12),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(text = stringResource(R.string.settings_health_title), style = MaterialTheme.typography.titleMedium)
                FadingText(
                    text = if (allGood) {
                        stringResource(R.string.settings_health_all_good)
                    } else {
                        val toFix = HEALTH_CHECKS - passed
                        pluralStringResource(R.plurals.settings_health_to_fix, toFix, toFix)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Surface(
                shape = CircleShape,
                color = if (allGood) MaterialTheme.colorScheme.primaryContainer else warning.container,
                contentColor = if (allGood) MaterialTheme.colorScheme.onPrimaryContainer else warning.content,
                modifier = Modifier.semantics { contentDescription = scoreSpoken },
            ) {
                Text(
                    text = stringResource(R.string.settings_health_score, passed, HEALTH_CHECKS),
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(horizontal = Dimens.space12, vertical = Dimens.space4),
                )
            }
        }
        HealthMeter(
            passed = passed,
            modifier = Modifier.padding(top = Dimens.space16, bottom = if (allGood) Dimens.space8 else Dimens.space4),
        )
        // Once every check passes the card shrinks to its header and full meter: nothing to do.
        val reduced = LocalReducedMotion.current
        AnimatedVisibility(
            visible = !allGood,
            enter = if (reduced) EnterTransition.None else expandVertically() + fadeIn(),
            exit = if (reduced) ExitTransition.None else shrinkVertically() + fadeOut(),
        ) {
            Column {
                HealthCheck(
                    ok = lockEnabled,
                    text = stringResource(if (lockEnabled) R.string.settings_health_lock_on else R.string.settings_health_lock_off),
                    actionLabel = stringResource(R.string.settings_health_turn_on),
                    onAction = onTurnOnLock,
                )
                HealthCheck(
                    ok = hiddenInRecents,
                    text = stringResource(if (hiddenInRecents) R.string.settings_health_recents_on else R.string.settings_health_recents_off),
                    actionLabel = stringResource(R.string.settings_health_turn_on),
                    onAction = onHideInRecents,
                )
                HealthCheck(
                    ok = backupOk,
                    text = when (backupAgeDays) {
                        null -> stringResource(R.string.settings_last_backup_never)
                        0L -> stringResource(R.string.settings_health_backup_today)
                        else -> pluralStringResource(R.plurals.settings_health_backup_days, backupAgeDays.toInt(), backupAgeDays.toInt())
                    },
                    actionLabel = stringResource(R.string.settings_health_back_up),
                    onAction = onBackUp,
                )
            }
        }
    }
}

private const val HEALTH_CHECKS = 3

/**
 * Three short bars, one per check: filled in the primary blue for each check that passes (filling
 * from the start, animated), a quiet track for the rest. Decorative — the pill says the score.
 */
@Composable
private fun HealthMeter(passed: Int, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Dimens.space4)) {
        repeat(HEALTH_CHECKS) { index ->
            val color by animateColorAsState(
                targetValue = if (index < passed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest,
                label = "healthMeter",
            )
            Box(
                Modifier
                    .weight(1f)
                    .height(6.dp)
                    .background(color, CircleShape),
            )
        }
    }
}

/** One line of [VaultHealth]: a check or warning icon, the words, and the fix while it fails. */
@Composable
private fun HealthCheck(ok: Boolean, text: String, actionLabel: String, onAction: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = if (ok) Icons.Outlined.CheckCircle else Icons.Outlined.Warning,
            contentDescription = null,
            tint = if (ok) MaterialTheme.colorScheme.primary else urgencyColors(ExpiryUrgency.WITHIN_7_DAYS).accent,
            modifier = Modifier.size(20.dp),
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = if (ok) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f).padding(start = Dimens.space12, end = Dimens.space8),
        )
        if (!ok) {
            FilledTonalButton(
                onClick = onAction,
                contentPadding = PaddingValues(horizontal = Dimens.space16),
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                ),
                modifier = Modifier.heightIn(min = 36.dp),
            ) { Text(actionLabel) }
        }
    }
}

/** A section's letter-spaced label, lined up with the rows' icons; 24 dp above it (8 + 16). */
@Composable
private fun SectionLabel(title: String) {
    LedgerLabel(title = title, inset = 0.dp, modifier = Modifier.padding(top = Dimens.space16))
}

@Composable
private fun SecuritySection(
    settings: SecuritySettings,
    onLockChange: (Boolean) -> Unit,
    onTimeoutClick: () -> Unit,
    onHideInRecentsChange: (Boolean) -> Unit,
) {
    SectionLabel(stringResource(R.string.settings_section_security))
    LedgerSwitchRow(
        title = stringResource(R.string.settings_lock_app),
        icon = painterOf(Icons.Outlined.Lock),
        summary = stringResource(R.string.settings_lock_app_summary),
        checked = settings.lockEnabled,
        onCheckedChange = onLockChange,
    )
    LedgerRow(
        title = stringResource(R.string.settings_lock_after),
        icon = painterResource(R.drawable.ic_schedule),
        summary = stringResource(settings.lockTimeout.labelRes()),
        onClick = onTimeoutClick,
        enabled = settings.lockEnabled,
        divider = true,
    )
    LedgerSwitchRow(
        title = stringResource(R.string.settings_hide_in_recents),
        icon = painterResource(R.drawable.ic_visibility_off),
        summary = stringResource(R.string.settings_hide_in_recents_summary),
        checked = settings.hideInRecents,
        onCheckedChange = onHideInRecentsChange,
        divider = true,
    )
}

@Composable
private fun RemindersSection(
    settings: AppSettings,
    onDaysClick: () -> Unit,
    onTimeClick: () -> Unit,
    onCardBillClick: () -> Unit,
) {
    val context = LocalContext.current
    SectionLabel(stringResource(R.string.settings_section_reminders))
    LedgerRow(
        title = stringResource(R.string.settings_reminder_days),
        icon = painterOf(Icons.Outlined.Notifications),
        summary = daysBeforeSummary(settings.reminderDaysBefore),
        onClick = onDaysClick,
    )
    LedgerRow(
        title = stringResource(R.string.settings_reminder_time),
        icon = painterResource(R.drawable.ic_schedule),
        value = formatTime(context, settings.reminderTime),
        onClick = onTimeClick,
        divider = true,
    )
    LedgerRow(
        title = stringResource(R.string.settings_card_bill_title),
        icon = painterResource(R.drawable.ic_category_card),
        summary = pluralStringResource(R.plurals.settings_card_bill_value, settings.cardBillDaysBefore, settings.cardBillDaysBefore),
        onClick = onCardBillClick,
        divider = true,
    )
}

@Composable
private fun AppearanceSection(
    settings: AppSettings,
    onThemeClick: () -> Unit,
    onDynamicColorChange: (Boolean) -> Unit,
) {
    SectionLabel(stringResource(R.string.settings_section_appearance))
    LedgerRow(
        title = stringResource(R.string.settings_theme),
        icon = painterResource(R.drawable.ic_dark_mode),
        value = stringResource(settings.themeMode.labelRes()),
        onClick = onThemeClick,
    )
    if (dynamicColorSupported) {
        LedgerSwitchRow(
            title = stringResource(R.string.settings_dynamic_color),
            icon = painterResource(R.drawable.ic_palette),
            summary = stringResource(R.string.settings_dynamic_color_summary),
            checked = settings.dynamicColor,
            onCheckedChange = onDynamicColorChange,
            divider = true,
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
    SectionLabel(stringResource(R.string.settings_section_documents))
    LedgerRow(
        title = stringResource(R.string.settings_people),
        icon = painterResource(R.drawable.ic_group),
        // None yet: a hint under the title; otherwise the count as the row's value.
        summary = if (peopleCount == 0) stringResource(R.string.settings_people_none) else null,
        value = peopleCount?.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.settings_people_count, it, it) },
        onClick = onOpenPeople,
    )
    LedgerRow(
        title = stringResource(R.string.settings_currency),
        icon = painterResource(R.drawable.ic_payments),
        value = currency ?: stringResource(R.string.settings_currency_device, deviceCurrency),
        onClick = onCurrencyClick,
        divider = true,
    )
    LedgerRow(
        title = stringResource(R.string.settings_storage_used),
        icon = painterResource(R.drawable.ic_storage),
        value = usage?.let { size(it.totalBytes) } ?: stringResource(R.string.settings_storage_measuring),
        summary = usage?.let {
            stringResource(R.string.settings_storage_breakdown, size(it.filesBytes), size(it.databaseBytes), size(it.thumbnailBytes))
        },
        divider = true,
    )
    LedgerRow(
        title = stringResource(R.string.settings_clear_thumbnails),
        icon = painterOf(Icons.Outlined.Delete),
        summary = stringResource(R.string.settings_clear_thumbnails_summary),
        onClick = onClearThumbnails,
        enabled = (usage?.thumbnailBytes ?: 0L) > 0L,
        divider = true,
    )
}

/**
 * Section 17: "Track money" shows the Money tab (off by default, D138); while it is on, the
 * reminder before a bill, the "Paid with" labels, the money categories and budgets can be set. Turning it
 * off keeps the data.
 */
@Composable
private fun MoneySection(
    enabled: Boolean,
    counts: MoneyCounts?,
    dueDaysBefore: Int,
    onEnabledChange: (Boolean) -> Unit,
    onDueDaysClick: () -> Unit,
    onOpenAccounts: () -> Unit,
    onOpenCategories: () -> Unit,
    onOpenBudgets: () -> Unit,
) {
    SectionLabel(stringResource(R.string.settings_section_money))
    LedgerSwitchRow(
        title = stringResource(R.string.settings_money_track),
        icon = painterResource(R.drawable.ic_payments),
        summary = stringResource(if (enabled) R.string.settings_money_track_on else R.string.settings_money_track_off),
        checked = enabled,
        onCheckedChange = onEnabledChange,
    )
    AnimatedVisibility(visible = enabled) {
        Column {
            LedgerRow(
                title = stringResource(R.string.settings_money_remind),
                icon = painterResource(R.drawable.ic_money_repeat),
                value = remindDaysText(dueDaysBefore),
                onClick = onDueDaysClick,
                divider = true,
            )
            LedgerRow(
                title = stringResource(R.string.money_paid_with),
                icon = painterResource(R.drawable.ic_money_wallet),
                value = counts?.let { pluralStringResource(R.plurals.settings_money_accounts, it.accounts, it.accounts) },
                onClick = onOpenAccounts,
                divider = true,
            )
            LedgerRow(
                title = stringResource(R.string.money_categories_title),
                icon = painterResource(R.drawable.ic_money_category),
                value = counts?.let { pluralStringResource(R.plurals.settings_money_categories, it.categories, it.categories) },
                onClick = onOpenCategories,
                divider = true,
            )
            LedgerRow(
                title = stringResource(R.string.budgets_title),
                icon = painterResource(R.drawable.ic_money_budget),
                value = counts?.let {
                    if (it.budgets == 0) stringResource(R.string.budgets_none) else pluralStringResource(R.plurals.settings_money_budgets, it.budgets, it.budgets)
                },
                onClick = onOpenBudgets,
                divider = true,
            )
        }
    }
}

/** The last backup's date and age, in the urgent color once it is overdue (or there is none). */
@Composable
private fun BackupSection(
    state: BackupSettingsState,
    ageDays: Long?,
    onOpenBackup: () -> Unit,
    onMonthlyReminderChange: (Boolean) -> Unit,
) {
    SectionLabel(stringResource(R.string.settings_section_backup))
    val last = state.lastBackupAt
    LedgerRow(
        title = stringResource(R.string.backup_title),
        icon = painterResource(R.drawable.ic_backup_restore),
        summary = when {
            last == null || ageDays == null -> stringResource(R.string.settings_last_backup_never)
            ageDays == 0L -> stringResource(R.string.settings_last_backup_today)
            else -> stringResource(
                R.string.settings_last_backup,
                DateFormatting.format(last),
                pluralStringResource(R.plurals.home_card_days_ago, ageDays.toInt(), ageDays.toInt()),
            )
        },
        summaryColor = if (backupOverdue(ageDays)) urgencyColors(ExpiryUrgency.WITHIN_7_DAYS).accent else Color.Unspecified,
        onClick = onOpenBackup,
    )
    LedgerSwitchRow(
        title = stringResource(R.string.settings_backup_reminder),
        icon = painterOf(Icons.Outlined.DateRange),
        summary = stringResource(R.string.settings_backup_reminder_summary),
        checked = state.monthlyReminder,
        onCheckedChange = onMonthlyReminderChange,
        divider = true,
    )
}

@Composable
private fun AboutSection(onPrivacyClick: () -> Unit, onLicensesClick: () -> Unit) {
    SectionLabel(stringResource(R.string.settings_section_about))
    LedgerRow(
        title = stringResource(R.string.settings_privacy_policy),
        icon = painterResource(R.drawable.ic_category_shield),
        onClick = onPrivacyClick,
    )
    LedgerRow(
        title = stringResource(R.string.licenses_title),
        icon = painterOf(Icons.AutoMirrored.Outlined.List),
        value = stringResource(R.string.settings_version, BuildConfig.VERSION_NAME),
        onClick = onLicensesClick,
        divider = true,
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

@ThemePreviews
@Composable
private fun VaultHealthPreview() {
    PreviewSurface {
        Column(Modifier.padding(horizontal = Dimens.screenPadding), verticalArrangement = Arrangement.spacedBy(Dimens.space8)) {
            VaultHealth(true, true, 34, {}, {}, {})
            VaultHealth(true, true, 2, {}, {}, {})
            AboutSection(onPrivacyClick = {}, onLicensesClick = {})
        }
    }
}
