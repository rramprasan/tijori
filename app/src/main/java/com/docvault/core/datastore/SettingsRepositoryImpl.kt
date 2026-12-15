package com.docvault.core.datastore

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import com.docvault.core.util.Money
import com.docvault.feature.money.domain.Commitment
import com.docvault.feature.reminders.domain.ReminderDefaults
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.time.LocalTime
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SettingsRepositoryImpl @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) : SettingsRepository {

    override val settings: Flow<AppSettings> = dataStore.data
        .map { prefs ->
            val defaults = AppSettings()
            AppSettings(
                themeMode = ThemeMode.fromName(prefs[KEY_THEME]),
                dynamicColor = prefs[KEY_DYNAMIC_COLOR] ?: defaults.dynamicColor,
                reminderDaysBefore = prefs[KEY_REMINDER_DAYS]
                    ?.mapNotNull { it.toIntOrNull() }
                    ?.filter { it in ReminderDefaults.AVAILABLE_DAYS_BEFORE }
                    ?.toSet()
                    ?: defaults.reminderDaysBefore,
                reminderTime = prefs[KEY_REMINDER_MINUTE]
                    ?.takeIf { it in 0 until MINUTES_PER_DAY }
                    ?.let { LocalTime.of(it / 60, it % 60) }
                    ?: defaults.reminderTime,
                defaultCurrency = Money.currencyOrNull(prefs[KEY_CURRENCY])?.currencyCode,
                cardBillDaysBefore = prefs[KEY_CARD_BILL_DAYS]
                    ?.takeIf { it in ReminderDefaults.CARD_BILL_DAYS_CHOICES }
                    ?: defaults.cardBillDaysBefore,
                moneyEnabled = prefs[KEY_MONEY_ENABLED] ?: defaults.moneyEnabled,
                moneyDueDaysBefore = prefs[KEY_MONEY_DUE_DAYS]
                    ?.takeIf { it in Commitment.REMIND_DAYS_CHOICES }
                    ?: defaults.moneyDueDaysBefore,
            )
        }
        .distinctUntilChanged()

    override val onboardingCompleted: Flow<Boolean> =
        dataStore.data.map { it[KEY_ONBOARDING_DONE] == true }.distinctUntilChanged()

    override suspend fun setThemeMode(mode: ThemeMode) {
        dataStore.edit { it[KEY_THEME] = mode.name }
    }

    override suspend fun setDynamicColor(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[KEY_DYNAMIC_COLOR] = enabled
            prefs.remove(KEY_DYNAMIC_COLOR_LEGACY)
        }
    }

    override suspend fun setReminderDaysBefore(days: Set<Int>) {
        val valid = days.filter { it in ReminderDefaults.AVAILABLE_DAYS_BEFORE }
        dataStore.edit { prefs -> prefs[KEY_REMINDER_DAYS] = valid.map(Int::toString).toSet() }
    }

    override suspend fun setReminderTime(time: LocalTime) {
        dataStore.edit { it[KEY_REMINDER_MINUTE] = time.hour * 60 + time.minute }
    }

    override suspend fun setDefaultCurrency(code: String?) {
        val valid = Money.currencyOrNull(code)?.currencyCode
        dataStore.edit { prefs ->
            if (valid == null) prefs.remove(KEY_CURRENCY) else prefs[KEY_CURRENCY] = valid
        }
    }

    override suspend fun setCardBillDaysBefore(days: Int) {
        if (days !in ReminderDefaults.CARD_BILL_DAYS_CHOICES) return
        dataStore.edit { it[KEY_CARD_BILL_DAYS] = days }
    }

    override suspend fun setOnboardingCompleted() {
        dataStore.edit { it[KEY_ONBOARDING_DONE] = true }
    }

    override suspend fun setMoneyEnabled(enabled: Boolean) {
        dataStore.edit { it[KEY_MONEY_ENABLED] = enabled }
    }

    override suspend fun setMoneyDueDaysBefore(days: Int) {
        if (days !in Commitment.REMIND_DAYS_CHOICES) return
        dataStore.edit { it[KEY_MONEY_DUE_DAYS] = days }
    }

    override val moneyPromptDismissed: Flow<Boolean> =
        dataStore.data.map { it[KEY_MONEY_PROMPT_DISMISSED] == true }.distinctUntilChanged()

    override suspend fun setMoneyPromptDismissed() {
        dataStore.edit { it[KEY_MONEY_PROMPT_DISMISSED] = true }
    }

    override val openingPlayedVersion: Flow<Int> =
        dataStore.data.map { it[KEY_OPENING_PLAYED_VERSION] ?: 0 }.distinctUntilChanged()

    override suspend fun setOpeningPlayedVersion(versionCode: Int) {
        dataStore.edit { it[KEY_OPENING_PLAYED_VERSION] = versionCode }
    }

    override suspend fun defaultCurrencyCode(): String =
        settings.first().defaultCurrency ?: Money.deviceCurrencyCode()

    private companion object {
        const val MINUTES_PER_DAY = 24 * 60
        val KEY_THEME = stringPreferencesKey("theme_mode")
        /**
         * "Match wallpaper colors" (section 11, Q1). A new key, so every install — new or
         * updated — starts with the brand palette; the section 8 key [KEY_DYNAMIC_COLOR_LEGACY]
         * (default on) is ignored and removed on the next change.
         */
        val KEY_DYNAMIC_COLOR = booleanPreferencesKey("match_wallpaper_colors")
        val KEY_DYNAMIC_COLOR_LEGACY = booleanPreferencesKey("dynamic_color")
        val KEY_REMINDER_DAYS = stringSetPreferencesKey("reminder_days_before")
        val KEY_REMINDER_MINUTE = intPreferencesKey("reminder_time_minute_of_day")
        val KEY_CURRENCY = stringPreferencesKey("default_currency")
        val KEY_CARD_BILL_DAYS = intPreferencesKey("card_bill_days_before")
        val KEY_ONBOARDING_DONE = booleanPreferencesKey("onboarding_completed")
        val KEY_OPENING_PLAYED_VERSION = intPreferencesKey("opening_played_version")
        val KEY_MONEY_ENABLED = booleanPreferencesKey("money_enabled")
        val KEY_MONEY_DUE_DAYS = intPreferencesKey("money_due_days_before")
        val KEY_MONEY_PROMPT_DISMISSED = booleanPreferencesKey("money_prompt_dismissed")
    }
}
