package com.docvault.core.util

import java.time.LocalDate
import java.time.temporal.TemporalAdjusters
import java.time.temporal.WeekFields
import java.util.Locale

/** Calendar boundaries shared by the Reminders tab and the expiry-sorted document list. */
object CalendarPeriods {

    /** Last day of [today]'s week; the week starts on the locale's first day of the week. */
    fun endOfWeek(today: LocalDate, locale: Locale = Locale.getDefault()): LocalDate {
        val lastDayOfWeek = WeekFields.of(locale).firstDayOfWeek.minus(1)
        return today.with(TemporalAdjusters.nextOrSame(lastDayOfWeek))
    }

    /** Last day of [today]'s month. */
    fun endOfMonth(today: LocalDate): LocalDate = today.with(TemporalAdjusters.lastDayOfMonth())
}
