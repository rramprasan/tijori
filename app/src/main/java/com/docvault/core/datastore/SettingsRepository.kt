package com.docvault.core.datastore

import kotlinx.coroutines.flow.Flow
import java.time.LocalTime

/** App settings (theme, reminder defaults, currency) and the onboarding flag, kept in DataStore. */
interface SettingsRepository {

    val settings: Flow<AppSettings>

    /** True once the first-launch introduction was finished or skipped. */
    val onboardingCompleted: Flow<Boolean>

    suspend fun setThemeMode(mode: ThemeMode)

    suspend fun setDynamicColor(enabled: Boolean)

    /** Values outside [com.docvault.feature.reminders.domain.ReminderDefaults.AVAILABLE_DAYS_BEFORE] are dropped. */
    suspend fun setReminderDaysBefore(days: Set<Int>)

    suspend fun setReminderTime(time: LocalTime)

    /** An ISO 4217 code, or null for the phone's currency. Unknown codes are stored as null. */
    suspend fun setDefaultCurrency(code: String?)

    /** Credit card bill reminder offset (section 13); values outside the choices are ignored. */
    suspend fun setCardBillDaysBefore(days: Int)

    suspend fun setOnboardingCompleted()

    /** Section 17: shows or hides Money (the data stays). */
    suspend fun setMoneyEnabled(enabled: Boolean)

    /** Section 17 part B: days before a bill is due for its reminder; values outside the choices are ignored. */
    suspend fun setMoneyDueDaysBefore(days: Int)

    /** True once Home's "Track bills and EMIs too?" card was dismissed or used (D138: shown once). */
    val moneyPromptDismissed: Flow<Boolean>

    suspend fun setMoneyPromptDismissed()

    /**
     * The app version (versionCode) that last played the opening moment (section 11, D1 / D70);
     * 0 if it never played. It plays again after the next update.
     */
    val openingPlayedVersion: Flow<Int>

    suspend fun setOpeningPlayedVersion(versionCode: Int)

    /** The currency for new documents: the setting, else the phone's currency (else INR). */
    suspend fun defaultCurrencyCode(): String
}
