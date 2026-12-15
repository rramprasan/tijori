package com.docvault.feature.backup.data

import com.docvault.core.util.CardNumberFormat
import com.docvault.core.util.Money
import com.docvault.feature.cards.data.CardDetailsEntity
import com.docvault.feature.cards.domain.Card
import com.docvault.feature.cards.domain.CardBillDates
import com.docvault.feature.cards.domain.CardNetwork
import com.docvault.feature.cards.domain.CardType
import com.docvault.feature.categories.data.CategoryEntity
import com.docvault.feature.documents.data.AttachmentEntity
import com.docvault.feature.documents.data.DocumentEntity
import com.docvault.feature.money.data.CommitmentEntity
import com.docvault.feature.money.data.MoneyAccountEntity
import com.docvault.feature.money.data.MoneyCategoryEntity
import com.docvault.feature.money.data.MoneyTransactionEntity
import com.docvault.feature.money.domain.AccountType
import com.docvault.feature.money.domain.Commitment
import com.docvault.feature.money.domain.CommitmentFrequency
import com.docvault.feature.money.domain.MoneyKind
import com.docvault.feature.money.domain.TransactionKind
import com.docvault.feature.people.data.PersonEntity
import com.docvault.feature.reminders.data.ReminderEntity
import com.docvault.feature.reminders.domain.ReminderRepeat
import com.docvault.feature.reminders.domain.ReminderType
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth

/**
 * The backup zip (D42):
 * ```
 * manifest.json            BackupManifest (always the first entry)
 * data.json                BackupData: categories, people, documents, attachments, reminders, cards, money
 * files/<attachmentId>.<ext>   the decrypted original of each attachment
 * skipped.json             optional, last: attachment ids whose file couldn't be read while writing
 * ```
 * JSON (not a copy of the database file) keeps backups readable across schema versions and
 * independent of this device's Keystore. Dates are ISO-8601 strings, enums their names.
 */
internal object BackupFormat {
    const val FORMAT = "tijori-backup"
    /**
     * 2: family members (`people`, `BackupDocument.personId`; section 14).
     * 3: cards (`cards`, `BackupCategory.systemKey`; section 13).
     * 4: money (`moneyAccounts`, `moneyCategories`, `moneyTransactions`; section 17 part A).
     * 5: bills and subscriptions (`commitments`, `BackupMoneyTransaction.commitmentId` and `.dueDate`;
     *    section 17 part B).
     * Versions 1 to 4 still restore.
     */
    const val FORMAT_VERSION = 5

    const val MANIFEST_ENTRY = "manifest.json"
    const val DATA_ENTRY = "data.json"
    const val SKIPPED_ENTRY = "skipped.json"
    const val FILES_PREFIX = "files/"

    /** Cap for the JSON entries (a personal backup's data.json is far smaller). */
    const val MAX_JSON_BYTES = 64L * 1024 * 1024

    val json = Json {
        ignoreUnknownKeys = true // Newer minor additions don't break older readers.
        prettyPrint = true
        encodeDefaults = true
    }

    fun fileEntryName(attachmentId: Long, extension: String) = "$FILES_PREFIX$attachmentId.$extension"
}

@Serializable
internal data class BackupManifest(
    val format: String,
    val formatVersion: Int,
    val appVersionName: String,
    val appVersionCode: Int,
    val databaseVersion: Int,
    /** ISO-8601 instant. */
    val createdAt: String,
    val categoryCount: Int,
    val documentCount: Int,
    val attachmentCount: Int,
    val reminderCount: Int,
    /** Family members (format 2; 0 in older backups). */
    val personCount: Int = 0,
    /** Cards (format 3; 0 in older backups). */
    val cardCount: Int = 0,
    /** Money transactions (format 4; 0 in older backups). */
    val moneyTransactionCount: Int = 0,
    /** Bills and subscriptions (format 5; 0 in older backups). */
    val commitmentCount: Int = 0,
    /** Plaintext bytes of all files in the backup (restore checks free space with it). */
    val fileBytes: Long,
)

@Serializable
internal data class BackupData(
    val categories: List<BackupCategory> = emptyList(),
    /** Format 2 (section 14). */
    val people: List<BackupPerson> = emptyList(),
    val documents: List<BackupDocument> = emptyList(),
    val attachments: List<BackupAttachment> = emptyList(),
    val reminders: List<BackupReminder> = emptyList(),
    /** Format 3 (section 13). */
    val cards: List<BackupCard> = emptyList(),
    /** Format 4 (section 17). Empty in older backups. */
    val moneyAccounts: List<BackupMoneyAccount> = emptyList(),
    val moneyCategories: List<BackupMoneyCategory> = emptyList(),
    val moneyTransactions: List<BackupMoneyTransaction> = emptyList(),
    /** Format 5 (section 17 part B). Empty in older backups. */
    val commitments: List<BackupCommitment> = emptyList(),
)

@Serializable
internal data class BackupCategory(
    val id: Long,
    val name: String,
    val iconKey: String,
    val colorHex: String,
    val isDefault: Boolean,
    val sortOrder: Int,
    /** Format 3: marks a category the app relies on, e.g. "cards" (section 13). */
    val systemKey: String? = null,
)

@Serializable
internal data class BackupPerson(
    val id: Long,
    val name: String,
    val colorHex: String,
    val sortOrder: Int,
    /** ISO-8601 instant. */
    val createdAt: String,
)

@Serializable
internal data class BackupDocument(
    val id: Long,
    val title: String,
    val categoryId: Long,
    val provider: String? = null,
    val referenceNumber: String? = null,
    val issueDate: String? = null,
    val expiryDate: String? = null,
    /** Minor units (D6). */
    val amount: Long? = null,
    val currency: String? = null,
    val notes: String? = null,
    val isFavorite: Boolean = false,
    val createdAt: String,
    val updatedAt: String,
    /** The family member's backup id (format 2); null = no one. */
    val personId: Long? = null,
)

@Serializable
internal data class BackupAttachment(
    val id: Long,
    val documentId: Long,
    val displayName: String,
    val mimeType: String,
    /** Zip entry holding the file, e.g. `files/12.pdf`. */
    val file: String,
    val sizeBytes: Long,
    val pageCount: Int? = null,
    val createdAt: String,
)

@Serializable
internal data class BackupReminder(
    val id: Long,
    val documentId: Long,
    val type: String,
    val offsetDays: Int? = null,
    val triggerDate: String,
    val repeat: String = ReminderRepeat.NONE.name,
    val message: String? = null,
    val isEnabled: Boolean = true,
    val lastFiredAt: String? = null,
)

@Serializable
internal data class BackupCard(
    val documentId: Long,
    val cardType: String,
    val network: String,
    val holderName: String? = null,
    val last4: String,
    /**
     * The full number as plain digits, only in backups with a password (the whole zip is
     * encrypted then). Null in plain backups: only [last4] is kept (section 13, Q2).
     */
    val number: String? = null,
    val expiryMonth: Int,
    val expiryYear: Int,
    val statementDay: Int? = null,
    val dueDay: Int? = null,
    /** Minor units, currency = the document's (D6). */
    val creditLimit: Long? = null,
    val helplinePhone: String? = null,
)

/** A "Paid with" label (format 4). [cardDocumentId] is the card's backup document id. */
@Serializable
internal data class BackupMoneyAccount(
    val id: Long,
    val name: String,
    val type: String,
    val cardDocumentId: Long? = null,
    val sortOrder: Int = 0,
    val isArchived: Boolean = false,
    val createdAt: String,
)

@Serializable
internal data class BackupMoneyCategory(
    val id: Long,
    val kind: String,
    val name: String,
    val iconKey: String,
    val colorHex: String,
    val sortOrder: Int = 0,
    /** "emi", "insurance": categories the app relies on (section 17). */
    val systemKey: String? = null,
)

/** Ids are backup ids of the rows they point at; null = none. */
@Serializable
internal data class BackupMoneyTransaction(
    val id: Long,
    val kind: String,
    /** Minor units (D6), > 0. */
    val amount: Long,
    val currency: String,
    val date: String,
    val categoryId: Long? = null,
    val accountId: Long? = null,
    val toAccountId: Long? = null,
    val personId: Long? = null,
    val documentId: Long? = null,
    val note: String? = null,
    val createdAt: String,
    val updatedAt: String,
    /** The bill it pays and the due it settles (format 5). */
    val commitmentId: Long? = null,
    val dueDate: String? = null,
)

/** A bill or subscription (format 5). Ids are backup ids of the rows they point at; null = none. */
@Serializable
internal data class BackupCommitment(
    val id: Long,
    val title: String,
    /** Minor units (D6); null when it varies. */
    val amount: Long? = null,
    val isVariable: Boolean = false,
    val currency: String,
    val frequency: String,
    val anchorDate: String,
    val dueDay: Int,
    val endDate: String? = null,
    val categoryId: Long? = null,
    val accountId: Long? = null,
    val personId: Long? = null,
    val documentId: Long? = null,
    val autoDebit: Boolean = false,
    val remindDaysBefore: Int? = null,
    val isActive: Boolean = true,
    val autoRecordedThrough: String? = null,
    val remindedOn: String? = null,
    /** Due dates the user skipped. */
    val skippedDues: List<String> = emptyList(),
    val createdAt: String,
)

@Serializable
internal data class BackupSkipped(val attachmentIds: List<Long>)

// --- Entities -> backup ---

internal fun CategoryEntity.toBackup() =
    BackupCategory(id, name, iconKey, colorHex, isDefault, sortOrder, systemKey)

internal fun PersonEntity.toBackup() = BackupPerson(id, name, colorHex, sortOrder, createdAt.toString())

internal fun DocumentEntity.toBackup() = BackupDocument(
    id = id,
    title = title,
    categoryId = categoryId,
    provider = provider,
    referenceNumber = referenceNumber,
    issueDate = issueDate?.toString(),
    expiryDate = expiryDate?.toString(),
    amount = amount,
    currency = currency,
    notes = notes,
    isFavorite = isFavorite,
    createdAt = createdAt.toString(),
    updatedAt = updatedAt.toString(),
    personId = personId,
)

internal fun AttachmentEntity.toBackup(file: String) = BackupAttachment(
    id = id,
    documentId = documentId,
    displayName = displayName,
    mimeType = mimeType,
    file = file,
    sizeBytes = sizeBytes,
    pageCount = pageCount,
    createdAt = createdAt.toString(),
)

internal fun ReminderEntity.toBackup() = BackupReminder(
    id = id,
    documentId = documentId,
    type = type.name,
    offsetDays = offsetDays,
    triggerDate = triggerDate.toString(),
    repeat = repeat.name,
    message = message,
    isEnabled = isEnabled,
    lastFiredAt = lastFiredAt?.toString(),
)

/** [number] is the full number for a password backup, else null (only the last 4 are kept). */
internal fun CardDetailsEntity.toBackup(number: CharArray?) = BackupCard(
    documentId = documentId,
    cardType = cardType.name,
    network = network.name,
    holderName = holderName,
    last4 = last4,
    number = number?.let(::String),
    expiryMonth = expiryMonth,
    expiryYear = expiryYear,
    statementDay = statementDay,
    dueDay = dueDay,
    creditLimit = creditLimit,
    helplinePhone = helplinePhone,
)

// --- Backup -> entities (ids and paths are filled in by the importer) ---
// Parsing errors surface as exceptions; the importer reports them as a damaged backup.

internal fun BackupDocument.toEntity(categoryId: Long, personId: Long?) = DocumentEntity(
    title = title.trim().ifEmpty { throw IllegalArgumentException("Document without a title") },
    categoryId = categoryId,
    provider = provider,
    referenceNumber = referenceNumber,
    issueDate = issueDate?.let(LocalDate::parse),
    expiryDate = expiryDate?.let(LocalDate::parse),
    amount = amount,
    currency = currency,
    notes = notes,
    isFavorite = isFavorite,
    createdAt = Instant.parse(createdAt),
    updatedAt = Instant.parse(updatedAt),
    personId = personId,
)

/** Null for reminder kinds this version doesn't know (skipped rather than failing the restore). */
internal fun BackupReminder.toEntityOrNull(documentId: Long): ReminderEntity? {
    val type = ReminderType.entries.firstOrNull { it.name == type } ?: return null
    val repeat = ReminderRepeat.entries.firstOrNull { it.name == repeat } ?: return null
    return ReminderEntity(
        documentId = documentId,
        type = type,
        offsetDays = offsetDays,
        triggerDate = LocalDate.parse(triggerDate),
        repeat = repeat,
        message = message,
        isEnabled = isEnabled,
        lastFiredAt = lastFiredAt?.let(Instant::parse),
    )
}

/**
 * The card without its number; [numberSealed] is filled in by the importer. Unknown type or
 * network names fall back like the database converters do.
 */
internal fun BackupCard.toEntity(documentId: Long, numberSealed: ByteArray?): CardDetailsEntity {
    require(last4.length == CardNumberFormat.LAST4_LENGTH && last4.all(Char::isDigit)) { "Bad card last 4" }
    require(expiryMonth in 1..12 && expiryYear in 1900..9999) { "Bad card expiry" }
    return CardDetailsEntity(
        documentId = documentId,
        cardType = CardType.entries.firstOrNull { it.name == cardType } ?: CardType.DEBIT,
        network = CardNetwork.entries.firstOrNull { it.name == network } ?: CardNetwork.OTHER,
        holderName = holderName,
        last4 = last4,
        numberSealed = numberSealed,
        expiryMonth = expiryMonth,
        expiryYear = expiryYear,
        statementDay = statementDay?.takeIf { it in Card.DAY_CHOICES },
        dueDay = dueDay?.takeIf { it in Card.DAY_CHOICES },
        creditLimit = creditLimit,
        helplinePhone = helplinePhone,
    )
}

// --- Money (format 4, section 17) ---

internal fun MoneyAccountEntity.toBackup() =
    BackupMoneyAccount(id, name, type.name, cardDocumentId, sortOrder, isArchived, createdAt.toString())

internal fun MoneyCategoryEntity.toBackup() =
    BackupMoneyCategory(id, kind.name, name, iconKey, colorHex, sortOrder, systemKey)

internal fun MoneyTransactionEntity.toBackup() = BackupMoneyTransaction(
    id = id,
    kind = kind.name,
    amount = amountMinor,
    currency = currencyCode,
    date = date.toString(),
    categoryId = categoryId,
    accountId = accountId,
    toAccountId = toAccountId,
    personId = personId,
    documentId = documentId,
    note = note,
    createdAt = createdAt.toString(),
    updatedAt = updatedAt.toString(),
    commitmentId = commitmentId,
    dueDate = dueDate?.toString(),
)

internal fun CommitmentEntity.toBackup(skippedDues: List<LocalDate>) = BackupCommitment(
    id = id,
    title = title,
    amount = amountMinor,
    isVariable = isVariable,
    currency = currencyCode,
    frequency = frequency.name,
    anchorDate = anchorDate.toString(),
    dueDay = dueDay,
    endDate = endDate?.toString(),
    categoryId = categoryId,
    accountId = accountId,
    personId = personId,
    documentId = documentId,
    autoDebit = autoDebit,
    remindDaysBefore = remindDaysBefore,
    isActive = isActive,
    autoRecordedThrough = autoRecordedThrough?.toString(),
    remindedOn = remindedOn?.toString(),
    skippedDues = skippedDues.map(LocalDate::toString),
    createdAt = createdAt.toString(),
)

/** Null for a kind this version doesn't know (skipped rather than failing the restore). */
internal fun BackupMoneyCategory.kindOrNull(): MoneyKind? = MoneyKind.entries.firstOrNull { it.name == kind }

/** Unknown types read like the database converter does. */
internal fun BackupMoneyAccount.typeOrDefault(): AccountType = AccountType.entries.firstOrNull { it.name == type } ?: AccountType.BANK

/**
 * The transaction with the ids already mapped to this phone's, or null when it can't be kept:
 * an unknown kind or currency, an amount of 0 or less, or a transfer that lost one of its two labels.
 * A category of the wrong kind is dropped (the caller passes only matching ones).
 */
internal fun BackupMoneyTransaction.toEntityOrNull(
    categoryId: Long?,
    accountId: Long?,
    toAccountId: Long?,
    personId: Long?,
    documentId: Long?,
    commitmentId: Long?,
): MoneyTransactionEntity? {
    val kind = TransactionKind.entries.firstOrNull { it.name == kind } ?: return null
    if (amount <= 0) return null
    val currency = Money.currencyOrNull(currency)?.currencyCode ?: return null
    val transfer = kind == TransactionKind.TRANSFER
    if (transfer && (accountId == null || toAccountId == null || accountId == toAccountId)) return null
    return MoneyTransactionEntity(
        kind = kind,
        amountMinor = amount,
        currencyCode = currency,
        date = LocalDate.parse(date),
        categoryId = if (transfer) null else categoryId,
        accountId = accountId,
        toAccountId = if (transfer) toAccountId else null,
        personId = personId,
        documentId = documentId,
        note = note?.trim()?.takeIf { it.isNotEmpty() },
        createdAt = Instant.parse(createdAt),
        updatedAt = Instant.parse(updatedAt),
        commitmentId = commitmentId.takeIf { dueDate != null },
        dueDate = dueDate?.let(LocalDate::parse),
    )
}

/**
 * The commitment with the ids already mapped to this phone's, or null for a frequency or currency
 * this version doesn't know (skipped rather than failing the restore; its payments stay).
 */
internal fun BackupCommitment.toEntityOrNull(
    title: String,
    categoryId: Long?,
    accountId: Long?,
    personId: Long?,
    documentId: Long?,
): CommitmentEntity? {
    val frequency = CommitmentFrequency.entries.firstOrNull { it.name == frequency } ?: return null
    val currency = Money.currencyOrNull(currency)?.currencyCode ?: return null
    require(dueDay in 1..31) { "Bad due day" }
    val amount = amount?.takeIf { it > 0 }
    return CommitmentEntity(
        title = title,
        amountMinor = amount,
        isVariable = isVariable || amount == null,
        currencyCode = currency,
        frequency = frequency,
        anchorDate = CardBillDates.dueIn(YearMonth.from(LocalDate.parse(anchorDate)), dueDay),
        dueDay = dueDay,
        endDate = endDate?.let(LocalDate::parse),
        categoryId = categoryId,
        accountId = accountId,
        personId = personId,
        documentId = documentId,
        autoDebit = autoDebit,
        remindDaysBefore = remindDaysBefore?.coerceIn(0, Commitment.MAX_REMIND_DAYS_BEFORE),
        isActive = isActive,
        autoRecordedThrough = autoRecordedThrough?.let(LocalDate::parse),
        remindedOn = remindedOn?.let(LocalDate::parse),
        createdAt = Instant.parse(createdAt),
    )
}
