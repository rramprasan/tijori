package com.docvault.core.datastore

import com.docvault.feature.money.domain.Commitment
import com.docvault.feature.reminders.domain.ReminderDefaults
import java.time.LocalTime

/** Light / dark appearance. [SYSTEM] follows the phone's dark theme setting. */
enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK,
    ;

    companion object {
        fun fromName(name: String?): ThemeMode = entries.firstOrNull { it.name == name } ?: SYSTEM
    }
}

/**
 * User preferences from Settings (section 8), kept in the app's DataStore (D28).
 *
 * @property reminderDaysBefore days before an expiry/due date for the automatic reminders, a
 *  subset of [ReminderDefaults.AVAILABLE_DAYS_BEFORE]; may be empty ("on the day" and "the day
 *  after" are always added, D30).
 * @property reminderTime time of day for the daily reminder check.
 * @property defaultCurrency ISO 4217 code for new documents, or null for the phone's currency.
 */
data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    /** "Match wallpaper colors" (Material You). Off by default: the brand palette first (section 11, Q1). */
    val dynamicColor: Boolean = false,
    val reminderDaysBefore: Set<Int> = ReminderDefaults.DAYS_BEFORE.toSet(),
    val reminderTime: LocalTime = ReminderDefaults.CHECK_TIME,
    val defaultCurrency: String? = null,
    /** Days before a credit card bill is due for its reminder (section 13): one of [ReminderDefaults.CARD_BILL_DAYS_CHOICES]. */
    val cardBillDaysBefore: Int = ReminderDefaults.CARD_BILL_DAYS_BEFORE,
    /**
     * Settings → Money → "Track money" (section 17, D138): shows the Money tab and Home's money
     * card. Off by default; turning it off hides Money and keeps its data.
     */
    val moneyEnabled: Boolean = false,
    /**
     * "Remind me before a due" (section 17 part B, D165): one of [Commitment.REMIND_DAYS_CHOICES].
     * A commitment can set its own days instead.
     */
    val moneyDueDaysBefore: Int = Commitment.REMIND_DAYS_BEFORE,
)
