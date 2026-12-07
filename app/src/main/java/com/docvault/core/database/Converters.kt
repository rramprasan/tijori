package com.docvault.core.database

import androidx.room.TypeConverter
import com.docvault.feature.cards.domain.CardNetwork
import com.docvault.feature.cards.domain.CardType
import com.docvault.feature.reminders.domain.ReminderRepeat
import com.docvault.feature.reminders.domain.ReminderType
import java.time.Instant
import java.time.LocalDate

/**
 * Room type converters.
 *
 * - [LocalDate] is stored as epoch day (INTEGER) so date range queries and sorting are numeric.
 * - [Instant] is stored as epoch milliseconds (INTEGER).
 * - Enums are stored by name (TEXT) so reordering enum constants never corrupts data.
 */
class Converters {

    @TypeConverter
    fun localDateToEpochDay(value: LocalDate?): Long? = value?.toEpochDay()

    @TypeConverter
    fun epochDayToLocalDate(value: Long?): LocalDate? = value?.let(LocalDate::ofEpochDay)

    @TypeConverter
    fun instantToEpochMilli(value: Instant?): Long? = value?.toEpochMilli()

    @TypeConverter
    fun epochMilliToInstant(value: Long?): Instant? = value?.let(Instant::ofEpochMilli)

    @TypeConverter
    fun reminderTypeToName(value: ReminderType?): String? = value?.name

    @TypeConverter
    fun nameToReminderType(value: String?): ReminderType? = value?.let(ReminderType::valueOf)

    @TypeConverter
    fun reminderRepeatToName(value: ReminderRepeat?): String? = value?.name

    @TypeConverter
    fun nameToReminderRepeat(value: String?): ReminderRepeat? = value?.let(ReminderRepeat::valueOf)

    @TypeConverter
    fun cardTypeToName(value: CardType?): String? = value?.name

    /** Unknown names (a newer version's) read as the closest safe value instead of crashing. */
    @TypeConverter
    fun nameToCardType(value: String?): CardType? = value?.let { name -> CardType.entries.firstOrNull { it.name == name } ?: CardType.DEBIT }

    @TypeConverter
    fun cardNetworkToName(value: CardNetwork?): String? = value?.name

    @TypeConverter
    fun nameToCardNetwork(value: String?): CardNetwork? =
        value?.let { name -> CardNetwork.entries.firstOrNull { it.name == name } ?: CardNetwork.OTHER }
}
