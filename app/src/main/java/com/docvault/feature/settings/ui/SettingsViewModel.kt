package com.docvault.feature.settings.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.docvault.core.datastore.AppSettings
import com.docvault.core.datastore.SettingsRepository
import com.docvault.core.datastore.ThemeMode
import com.docvault.core.notifications.NotificationHelper
import com.docvault.core.util.Money
import com.docvault.feature.backup.domain.BackupRepository
import com.docvault.feature.money.domain.BudgetRepository
import com.docvault.feature.money.domain.MoneyRepository
import com.docvault.feature.money.work.MoneyDueChecker
import com.docvault.feature.people.domain.PersonRepository
import com.docvault.feature.reminders.work.ReminderWorkScheduler
import com.docvault.feature.security.data.AppLockManager
import com.docvault.feature.security.domain.LockTimeout
import com.docvault.feature.security.domain.SecuritySettings
import com.docvault.feature.security.domain.SecuritySettingsRepository
import com.docvault.feature.settings.domain.StorageRepository
import com.docvault.feature.settings.domain.StorageUsage
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalTime
import com.docvault.feature.cards.domain.CardRepository
import javax.inject.Inject

/** Backup group of the Settings tab (section 7). */
data class BackupSettingsState(val lastBackupAt: Instant?, val monthlyReminder: Boolean)

/** Settings → Money counts (section 17). */
data class MoneyCounts(val accounts: Int, val categories: Int, val budgets: Int = 0)

sealed interface SettingsEvent {
    data object ThumbnailsCleared : SettingsEvent
}

/**
 * Settings tab: appearance, reminders, default currency (section 8), security (section 6),
 * backup (section 7), storage and about (section 8).
 */
@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
    private val securitySettings: SecuritySettingsRepository,
    private val appLockManager: AppLockManager,
    private val backupRepository: BackupRepository,
    private val storageRepository: StorageRepository,
    private val reminderWorkScheduler: ReminderWorkScheduler,
    personRepository: PersonRepository,
    private val cardRepository: CardRepository,
    private val moneyRepository: MoneyRepository,
    budgetRepository: BudgetRepository,
    private val notificationHelper: NotificationHelper,
    private val moneyDueChecker: MoneyDueChecker,
) : ViewModel() {

    /** Section 17: how many "Paid with" labels (in use), money categories and budgets there are; null until loaded. */
    val moneyCounts: StateFlow<MoneyCounts?> = combine(
        moneyRepository.observeAccounts(),
        moneyRepository.observeCategories(),
        budgetRepository.observeBudgets(),
    ) { accounts, categories, budgets ->
        MoneyCounts(accounts = accounts.count { it.isPickable }, categories = categories.size, budgets = budgets.size)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** How many family members there are (section 14); null until loaded. */
    val peopleCount: StateFlow<Int?> = personRepository.observeAll().map { it.size }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Null until loaded. */
    val settings: StateFlow<AppSettings?> = settingsRepository.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Null until loaded. */
    val security: StateFlow<SecuritySettings?> = securitySettings.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Null until loaded. */
    val backup: StateFlow<BackupSettingsState?> =
        combine(backupRepository.lastBackupAt, backupRepository.monthlyReminderEnabled, ::BackupSettingsState)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _storage = MutableStateFlow<StorageUsage?>(null)

    /** Null until measured; refreshed with [refreshStorage]. */
    val storage: StateFlow<StorageUsage?> = _storage.asStateFlow()

    private val _events = Channel<SettingsEvent>(Channel.BUFFERED)
    val events: Flow<SettingsEvent> = _events.receiveAsFlow()

    /** The phone's own currency, shown as the "Phone default" choice. */
    val deviceCurrency: String = Money.deviceCurrencyCode()

    // Appearance

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { settingsRepository.setThemeMode(mode) }
    }

    fun setDynamicColor(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setDynamicColor(enabled) }
    }

    // Reminders

    /** Section 13: moves every credit card bill reminder to the new offset. */
    fun setCardBillDaysBefore(days: Int) {
        viewModelScope.launch { cardRepository.setBillReminderDaysBefore(days) }
    }

    fun setReminderDaysBefore(days: Set<Int>) {
        viewModelScope.launch { settingsRepository.setReminderDaysBefore(days) }
    }

    fun setReminderTime(time: LocalTime) {
        viewModelScope.launch {
            if (settingsRepository.settings.first().reminderTime == time) return@launch
            settingsRepository.setReminderTime(time)
            reminderWorkScheduler.reschedule(time)
        }
    }

    // Documents

    /** [code] null = follow the phone's currency. */
    fun setDefaultCurrency(code: String?) {
        viewModelScope.launch {
            val from = settingsRepository.defaultCurrencyCode()
            settingsRepository.setDefaultCurrency(code)
            val to = settingsRepository.defaultCurrencyCode()
            val entries = if (from == to) 0 else moneyRepository.countInCurrency(from)
            _currencySwitch.value = if (entries > 0) CurrencySwitch(from, to, entries) else null
        }
    }

    private val _currencySwitch = MutableStateFlow<CurrencySwitch?>(null)

    /** Asks what happens to the money entries in the old currency (D158); null = nothing to ask. */
    val currencySwitch: StateFlow<CurrencySwitch?> = _currencySwitch.asStateFlow()

    /** [relabel] puts the new currency on the old entries; otherwise they stay out of the totals. */
    fun answerCurrencySwitch(relabel: Boolean) {
        val switch = _currencySwitch.value ?: return
        _currencySwitch.value = null
        if (relabel) viewModelScope.launch { moneyRepository.relabelCurrency(switch.from, switch.to) }
    }

    // Money (section 17)

    /** Shows or hides the Money tab; its data stays (D138). */
    fun setMoneyEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setMoneyEnabled(enabled)
            // Turned on here: Home's "Track bills and EMIs too?" card has done its job.
            if (enabled) {
                settingsRepository.setMoneyPromptDismissed()
                moneyDueChecker.refresh()
            } else {
                notificationHelper.cancelMoney()
                notificationHelper.cancelBudgets()
                notificationHelper.cancelDebts()
            }
        }
    }

    /** "Remind me before a bill is due", for the bills that don't set their own (D165). */
    fun setMoneyDueDaysBefore(days: Int) {
        viewModelScope.launch { settingsRepository.setMoneyDueDaysBefore(days) }
    }

    // Backup

    fun setMonthlyBackupReminder(enabled: Boolean) {
        viewModelScope.launch { backupRepository.setMonthlyReminderEnabled(enabled) }
    }

    // Security

    /** Called after the user confirmed with biometrics / screen lock. */
    fun setLockEnabled(enabled: Boolean) {
        viewModelScope.launch { securitySettings.setLockEnabled(enabled) }
    }

    fun setLockTimeout(timeout: LockTimeout) {
        viewModelScope.launch { securitySettings.setLockTimeout(timeout) }
    }

    fun setHideInRecents(hide: Boolean) {
        viewModelScope.launch { securitySettings.setHideInRecents(hide) }
    }

    /** The confirm prompt sends the app to the background briefly; don't lock because of it. */
    fun onAuthenticationStarted() = appLockManager.onAuthenticationStarted()

    fun onAuthenticationFinished(success: Boolean) = appLockManager.onAuthenticationFinished(success)

    // Storage

    fun refreshStorage() {
        viewModelScope.launch { _storage.value = storageRepository.usage() }
    }

    fun clearThumbnailCache() {
        viewModelScope.launch {
            storageRepository.clearThumbnailCache()
            _storage.value = storageRepository.usage()
            _events.send(SettingsEvent.ThumbnailsCleared)
        }
    }
}

/** The default currency changed while [entries] money entries are in the old one. */
data class CurrencySwitch(val from: String, val to: String, val entries: Int)
