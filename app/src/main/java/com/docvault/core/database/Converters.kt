package com.docvault.core.database

import androidx.room.TypeConverter
import com.docvault.feature.cards.domain.CardNetwork
import com.docvault.feature.cards.domain.CardType
import com.docvault.feature.money.domain.AccountType
import com.docvault.feature.money.domain.CommitmentFrequency
import com.docvault.feature.money.domain.DebtDirection
import com.docvault.feature.money.domain.LoanEventKind
import com.docvault.feature.money.domain.LoanType
import com.docvault.feature.money.domain.MoneyKind
import com.docvault.feature.money.domain.PrepayMode
import com.docvault.feature.money.domain.TransactionKind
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

    // Money (section 17). Unknown names (a newer version's) read as a safe value instead of crashing.

    @TypeConverter
    fun accountTypeToName(value: AccountType?): String? = value?.name

    @TypeConverter
    fun nameToAccountType(value: String?): AccountType? =
        value?.let { name -> AccountType.entries.firstOrNull { it.name == name } ?: AccountType.BANK }

    @TypeConverter
    fun moneyKindToName(value: MoneyKind?): String? = value?.name

    @TypeConverter
    fun nameToMoneyKind(value: String?): MoneyKind? =
        value?.let { name -> MoneyKind.entries.firstOrNull { it.name == name } ?: MoneyKind.EXPENSE }

    @TypeConverter
    fun transactionKindToName(value: TransactionKind?): String? = value?.name

    @TypeConverter
    fun nameToTransactionKind(value: String?): TransactionKind? =
        value?.let { name -> TransactionKind.entries.firstOrNull { it.name == name } ?: TransactionKind.EXPENSE }

    @TypeConverter
    fun commitmentFrequencyToName(value: CommitmentFrequency?): String? = value?.name

    @TypeConverter
    fun nameToCommitmentFrequency(value: String?): CommitmentFrequency? =
        value?.let { name -> CommitmentFrequency.entries.firstOrNull { it.name == name } ?: CommitmentFrequency.MONTHLY }

    @TypeConverter
    fun loanTypeToName(value: LoanType?): String? = value?.name

    @TypeConverter
    fun nameToLoanType(value: String?): LoanType? =
        value?.let { name -> LoanType.entries.firstOrNull { it.name == name } ?: LoanType.OTHER }

    @TypeConverter
    fun loanEventKindToName(value: LoanEventKind?): String? = value?.name

    /** A rate change without a rate changes nothing: an unknown kind is never taken for a payment. */
    @TypeConverter
    fun nameToLoanEventKind(value: String?): LoanEventKind? =
        value?.let { name -> LoanEventKind.entries.firstOrNull { it.name == name } ?: LoanEventKind.RATE_CHANGE }

    @TypeConverter
    fun prepayModeToName(value: PrepayMode?): String? = value?.name

    @TypeConverter
    fun nameToPrepayMode(value: String?): PrepayMode? =
        value?.let { name -> PrepayMode.entries.firstOrNull { it.name == name } ?: PrepayMode.REDUCE_TENURE }

    @TypeConverter
    fun debtDirectionToName(value: DebtDirection?): String? = value?.name

    /** An unknown direction is read as lent: it then shows, and can be corrected. */
    @TypeConverter
    fun nameToDebtDirection(value: String?): DebtDirection? =
        value?.let { name -> DebtDirection.entries.firstOrNull { it.name == name } ?: DebtDirection.LENT }
}