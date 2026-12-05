package com.docvault.core.util

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** Date helpers shared by the screens. Formats follow the device locale. */
object DateFormatting {

    private val mediumDate: DateTimeFormatter = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)

    /** e.g. "3 Dec 2026" / "Dec 3, 2026", depending on the locale. */
    fun format(date: LocalDate): String = date.format(mediumDate.withLocale(java.util.Locale.getDefault()))

    /** The local calendar day of [instant], formatted like [format]. */
    fun format(instant: Instant): String = format(instant.atZone(ZoneId.systemDefault()).toLocalDate())

    /**
     * Material 3 date pickers work in UTC milliseconds at midnight. These convert without any
     * time-zone shift, so the picked day is the stored day.
     */
    fun toPickerMillis(date: LocalDate): Long = date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

    fun fromPickerMillis(millis: Long): LocalDate = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
}
