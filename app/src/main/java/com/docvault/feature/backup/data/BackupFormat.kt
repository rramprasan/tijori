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
import com.docvault.feature.money.data.BudgetEntity
import com.docvault.feature.money.data.CardBillingEntity
import com.docvault.feature.money.data.CardStatementEntity
import com.docvault.feature.money.data.CommitmentEntity
import com.docvault.feature.money.data.DebtEntity
import com.docvault.feature.money.data.LoanDetailsEntity
import com.docvault.feature.money.data.LoanEventEntity
import com.docvault.feature.money.data.MoneyAccountEntity
import com.docvault.feature.money.data.MoneyCategoryEntity
import com.docvault.feature.money.data.MoneyTransactionEntity
import com.docvault.feature.money.domain.AccountType
import com.docvault.feature.money.domain.Commitment
import com.docvault.feature.money.domain.CommitmentFrequency
import com.docvault.feature.money.domain.DebtDirection
import com.docvault.feature.money.domain.Loan
import com.docvault.feature.money.domain.LoanEventKind
import com.docvault.feature.money.domain.LoanType
import com.docvault.feature.money.domain.MoneyKind
import com.docvault.feature.money.domain.PrepayMode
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
     * 6: loans (`loans`, the "loans" `BackupCategory.systemKey`, `BackupMoneyTransaction.principal`
     *    and `.interest`; section 17 part C).
     * 7: card bills (`BackupCard.statements`, `.billsTrackedFrom` and `.billPaymentIsSpending`; section 17 part D).
     * 8: budgets (`budgets`; section 17 part D).
     * 9: lend & borrow (`debts`; section 17 part D).
     * Versions 1 to 8 still restore.
     */
    const val FORMAT_VERSION = 9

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
    /** Loans (format 6; 0 in older backups). */
    val loanCount: Int = 0,
    /** Budgets (format 8; 0 in older backups). */
    val budgetCount: Int = 0,
    /** Money lent and borrowed (format 9; 0 in older backups). */
    val debtCount: Int = 0,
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
    /** Format 6 (section 17 part C). Empty in older backups. */
    val loans: List<BackupLoan> = emptyList(),
    /** Format 8 (section 17 part D). Empty in older backups. */
    val budgets: List<BackupBudget> = emptyList(),
    /** Format 9 (section 17 part D). Empty in older backups. */
    val debts: List<BackupDebt> = emptyList(),
)

/** Money lent or borrowed (format 9). Dates are ISO dates, times ISO instants. */
@Serializable
internal data class BackupDebt(
    /** `LENT` or `BORROWED`. */
    val direction: String,
    val name: String,
    /** Minor units (D6), more than 0. */
    val amount: Long,
    /** What came back so far, 0 up to [amount]. */
    val repaid: Long = 0,
    val currency: String,
    val date: String,
    val remindOn: String? = null,
    val remindedOn: String? = null,
    val note: String? = null,
    val settledOn: String? = null,
    val createdAt: String,
    val updatedAt: String? = null,
)

/** A monthly limit of an expense category (format 8). [categoryId] is the backup's money category id. */
@Serializable
internal data class BackupBudget(
    val categoryId: Long,
    /** Minor units (D6), more than 0. */
    val limit: Long,
    val currency: String,
    /** The day "budget reached" was told (ISO date). */
    val notifiedOn: String? = null,
    val createdAt: String,
)

@Serializable
internal data class BackupCategory(
    val id: Long,
    val name: String,
    val iconKey: String,
    val colorHex: String,
    val isDefault: Boolean,
    val sortOrder: Int,
    /** Marks a category the app relies on: "cards" (format 3, section 13), "loans" (format 6, section 17). */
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
    /** What Money knows about a credit card's bills (format 7); null = Money doesn't follow the card. */
    val billsTrackedFrom: String? = null,
    val billPaymentIsSpending: Boolean = false,
    val statements: List<BackupCardStatement> = emptyList(),
)

/** A credit card statement the user typed the amount of (format 7). */
@Serializable
internal data class BackupCardStatement(
    val date: String,
    val dueDate: String,
    /** Minor units (D6); 0 = nothing to pay. */
    val amount: Long,
    val currency: String,
    val isSettled: Boolean = false,
    val createdAt: String,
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
    /** "emi", "insurance", "card_bill" (format 7): categories the app relies on (section 17). */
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
    /** How an EMI or prepayment splits, minor units (format 6). */
    val principal: Long? = null,
    val interest: Long? = null,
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

/** The loan details of a document (format 6). Amounts in minor units (D6). */
@Serializable
internal data class BackupLoan(
    val documentId: Long,
    val loanType: String,
    val principal: Long,
    val currency: String,
    /** 875 = 8.75 % a year. */
    val annualRateBps: Int,
    val tenureMonths: Int,
    val firstEmiDate: String,
    val dueDay: Int,
    val emi: Long,
    val accountId: Long? = null,
    val autoDebit: Boolean = false,
    val trackedFrom: String,
    val closedOn: String? = null,
    val remindDaysBefore: Int? = null,
    val autoRecordedThrough: String? = null,
    val remindedOn: String? = null,
    val events: List<BackupLoanEvent> = emptyList(),
)

/** A prepayment or rate change of a loan (format 6). */
@Serializable
internal data class BackupLoanEvent(
    val date: String,
    val kind: String,
    val amount: Long? = null,
    val newRateBps: Int? = null,
    val mode: String,
    val newEmi: Long? = null,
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
internal fun CardDetailsEntity.toBackup(
    number: CharArray?,
    billing: CardBillingEntity?,
    statements: List<CardStatementEntity>,
) = BackupCard(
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
    billsTrackedFrom = billing?.trackedFrom?.toString(),
    billPaymentIsSpending = billing?.paymentIsSpending == true,
    statements = statements.map {
        BackupCardStatement(
            date = it.statementDate.toString(),
            dueDate = it.dueDate.toString(),
            amount = it.amountMinor,
            currency = it.currencyCode,
            isSettled = it.isSettled,
            createdAt = it.createdAt.toString(),
        )
    },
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

internal fun BackupCard.toBillingOrNull(documentId: Long): CardBillingEntity? =
    billsTrackedFrom?.let { CardBillingEntity(documentId, LocalDate.parse(it), billPaymentIsSpending) }

/** Null for a currency this version doesn't know (skipped rather than failing the restore). */
internal fun BackupCardStatement.toEntityOrNull(cardDocumentId: Long): CardStatementEntity? {
    val currency = Money.currencyOrNull(currency)?.currencyCode ?: return null
    val date = LocalDate.parse(date)
    val dueDate = LocalDate.parse(dueDate)
    require(amount >= 0 && dueDate > date) { "Bad card statement" }
    return CardStatementEntity(cardDocumentId, date, dueDate, amount, currency, isSettled, Instant.parse(createdAt))
}

// --- Budgets (format 8, section 17 part D) ---

internal fun BudgetEntity.toBackup() = BackupBudget(
    categoryId = categoryId,
    limit = limitMinor,
    currency = currencyCode,
    notifiedOn = notifiedOn?.toString(),
    createdAt = createdAt.toString(),
)

/** Null for a currency this version doesn't know or a limit that isn't one (skipped rather than failing the restore). */
internal fun BackupBudget.toEntityOrNull(categoryId: Long): BudgetEntity? {
    val currency = Money.currencyOrNull(currency)?.currencyCode ?: return null
    if (limit <= 0) return null
    return BudgetEntity(
        categoryId = categoryId,
        limitMinor = limit,
        currencyCode = currency,
        notifiedOn = notifiedOn?.let(LocalDate::parse),
        createdAt = Instant.parse(createdAt),
    )
}

// --- Lend & borrow (format 9, section 17 part D) ---

internal fun DebtEntity.toBackup() = BackupDebt(
    direction = direction.name,
    name = name,
    amount = amountMinor,
    repaid = repaidMinor,
    currency = currencyCode,
    date = date.toString(),
    remindOn = remindOn?.toString(),
    remindedOn = remindedOn?.toString(),
    note = note,
    settledOn = settledOn?.toString(),
    createdAt = createdAt.toString(),
    updatedAt = updatedAt.toString(),
)

/**
 * Null for a direction or currency this version doesn't know, no name, or amounts that aren't
 * ones (skipped rather than failing the restore). A repaid amount above the amount is cut to it.
 */
internal fun BackupDebt.toEntityOrNull(): DebtEntity? {
    val direction = DebtDirection.entries.firstOrNull { it.name == direction } ?: return null
    val currency = Money.currencyOrNull(currency)?.currencyCode ?: return null
    val name = name.trim().takeIf { it.isNotEmpty() } ?: return null
    if (amount <= 0 || repaid < 0) return null
    val createdAt = Instant.parse(createdAt)
    return DebtEntity(
        direction = direction,
        name = name,
        amountMinor = amount,
        repaidMinor = repaid.coerceAtMost(amount),
        currencyCode = currency,
        date = LocalDate.parse(date),
        remindOn = remindOn?.let(LocalDate::parse),
        remindedOn = remindedOn?.let(LocalDate::parse),
        note = note?.trim()?.takeIf { it.isNotEmpty() },
        settledOn = settledOn?.let(LocalDate::parse),
        createdAt = createdAt,
        updatedAt = updatedAt?.let(Instant::parse) ?: createdAt,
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
    principal = principalMinor,
    interest = interestMinor,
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

internal fun LoanDetailsEntity.toBackup(events: List<LoanEventEntity>) = BackupLoan(
    documentId = documentId,
    loanType = loanType.name,
    principal = principalMinor,
    currency = currencyCode,
    annualRateBps = annualRateBps,
    tenureMonths = tenureMonths,
    firstEmiDate = firstEmiDate.toString(),
    dueDay = dueDay,
    emi = emiMinor,
    accountId = accountId,
    autoDebit = autoDebit,
    trackedFrom = trackedFrom.toString(),
    closedOn = closedOn?.toString(),
    remindDaysBefore = remindDaysBefore,
    autoRecordedThrough = autoRecordedThrough?.toString(),
    remindedOn = remindedOn?.toString(),
    events = events.map {
        BackupLoanEvent(
            date = it.date.toString(),
            kind = it.kind.name,
            amount = it.amountMinor,
            newRateBps = it.newRateBps,
            mode = it.mode.name,
            newEmi = it.newEmiMinor,
            createdAt = it.createdAt.toString(),
        )
    },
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
    val splits = principal != null && interest != null && principal >= 0 && interest >= 0 && principal + interest == amount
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
        // A bill that couldn't be kept takes the due with it.
        dueDate = dueDate?.takeIf { this.commitmentId == null || commitmentId != null }?.let(LocalDate::parse),
        principalMinor = principal.takeIf { splits },
        interestMinor = interest.takeIf { splits },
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

/**
 * The loan with the ids already mapped to this phone's, or null for a currency this version doesn't
 * know (its document and payments stay). An unknown type falls back like the database converter does.
 */
internal fun BackupLoan.toEntityOrNull(documentId: Long, accountId: Long?): LoanDetailsEntity? {
    val currency = Money.currencyOrNull(currency)?.currencyCode ?: return null
    require(principal > 0 && emi > 0) { "Bad loan amount" }
    require(annualRateBps in 0..Loan.MAX_RATE_BPS && tenureMonths in 1..Loan.MAX_TENURE_MONTHS) { "Bad loan terms" }
    require(dueDay in 1..31) { "Bad due day" }
    return LoanDetailsEntity(
        documentId = documentId,
        loanType = LoanType.entries.firstOrNull { it.name == loanType } ?: LoanType.OTHER,
        principalMinor = principal,
        currencyCode = currency,
        annualRateBps = annualRateBps,
        tenureMonths = tenureMonths,
        firstEmiDate = CardBillDates.dueIn(YearMonth.from(LocalDate.parse(firstEmiDate)), dueDay),
        dueDay = dueDay,
        emiMinor = emi,
        accountId = accountId,
        autoDebit = autoDebit,
        trackedFrom = LocalDate.parse(trackedFrom),
        closedOn = closedOn?.let(LocalDate::parse),
        remindDaysBefore = remindDaysBefore?.coerceIn(0, Commitment.MAX_REMIND_DAYS_BEFORE),
        autoRecordedThrough = autoRecordedThrough?.let(LocalDate::parse),
        remindedOn = remindedOn?.let(LocalDate::parse),
    )
}

/** Null for a kind this version doesn't know, or without the value its kind needs. */
internal fun BackupLoanEvent.toEntityOrNull(loanDocumentId: Long): LoanEventEntity? {
    val kind = LoanEventKind.entries.firstOrNull { it.name == kind } ?: return null
    val amount = amount?.takeIf { kind == LoanEventKind.PREPAYMENT && it > 0 }
    val rate = newRateBps?.takeIf { kind == LoanEventKind.RATE_CHANGE && it in 0..Loan.MAX_RATE_BPS }
    if (amount == null && rate == null) return null
    return LoanEventEntity(
        loanDocumentId = loanDocumentId,
        date = LocalDate.parse(date),
        kind = kind,
        amountMinor = amount,
        newRateBps = rate,
        mode = PrepayMode.entries.firstOrNull { it.name == mode } ?: PrepayMode.REDUCE_TENURE,
        newEmiMinor = newEmi?.takeIf { it > 0 },
        createdAt = Instant.parse(createdAt),
    )
}
