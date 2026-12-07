package com.docvault.feature.documents.ui.edit

import androidx.lifecycle.SavedStateHandle
import com.docvault.core.util.CardNumberFormat
import com.docvault.core.util.Money
import com.docvault.feature.cards.domain.Card
import com.docvault.feature.cards.domain.CardInput
import com.docvault.feature.cards.domain.CardNetwork
import com.docvault.feature.cards.domain.CardType
import com.docvault.feature.documents.domain.Document
import java.time.LocalDate
import java.time.YearMonth

/**
 * What the user typed into the add/edit form. Text stays as typed (amount included) until Save,
 * so nothing is lost or reformatted while editing.
 */
data class DocumentForm(
    val title: String = "",
    val categoryId: Long? = null,
    val provider: String = "",
    val referenceNumber: String = "",
    val issueDate: LocalDate? = null,
    val expiryDate: LocalDate? = null,
    val amount: String = "",
    val currency: String = "",
    val notes: String = "",
    val isFavorite: Boolean = false,
    /** The family member it belongs to (section 14); null = Everyone / no one. */
    val personId: Long? = null,
    /** Section 13, Cards category only. The number itself is never here (view model memory only). */
    val card: CardForm = CardForm(),
)

/**
 * The card fields of the form (section 13). Text stays as typed, like the rest of the form.
 * @property network null = follow the guess from the typed number (or the stored card's).
 * @property expiry up to 4 digits, `MMYY`.
 */
data class CardForm(
    val type: CardType = CardType.CREDIT,
    val network: CardNetwork? = null,
    val holder: String = "",
    val expiry: String = "",
    val statementDay: Int? = null,
    val dueDay: Int? = null,
    val limit: String = "",
    val helpline: String = "",
) {
    /** The expiry month typed, or null if `MMYY` isn't complete and valid. */
    val expiryMonth: YearMonth?
        get() {
            if (expiry.length != 4) return null
            val month = expiry.take(2).toIntOrNull()?.takeIf { it in 1..12 } ?: return null
            val year = expiry.takeLast(2).toIntOrNull() ?: return null
            return YearMonth.of(2000 + year, month)
        }

    fun effectiveNetwork(number: String, stored: CardNetwork?): CardNetwork =
        network ?: CardNumberFormat.guessNetwork(number) ?: stored ?: CardNetwork.OTHER
}

/** Which fields fail validation (shown after the first Save attempt). */
data class FormErrors(
    val titleMissing: Boolean = false,
    val categoryMissing: Boolean = false,
    val amountInvalid: Boolean = false,
    val currencyInvalid: Boolean = false,
    /** Section 13: neither the last 4 digits nor a full number (12–19 digits). */
    val cardNumberInvalid: Boolean = false,
    val cardExpiryInvalid: Boolean = false,
    val cardLimitInvalid: Boolean = false,
) {
    val any: Boolean
        get() = titleMissing || categoryMissing || amountInvalid || currencyInvalid ||
            cardNumberInvalid || cardExpiryInvalid || cardLimitInvalid
}

/**
 * @param isCard the Cards category is chosen: the card fields count and the amount doesn't.
 * @param cardNumber the digits typed this time ("" = keep the stored number, if [hasStoredCard]).
 */
fun DocumentForm.validate(isCard: Boolean = false, cardNumber: String = "", hasStoredCard: Boolean = false): FormErrors {
    val hasAmount = amount.isNotBlank() && !isCard
    val hasLimit = isCard && card.type == CardType.CREDIT && card.limit.isNotBlank()
    val numberOk = when (cardNumber.length) {
        0 -> hasStoredCard
        CardNumberFormat.LAST4_LENGTH -> true
        in CardNumberFormat.MIN_LENGTH..CardNumberFormat.MAX_LENGTH -> true
        else -> false
    }
    return FormErrors(
        titleMissing = title.isBlank(),
        categoryMissing = categoryId == null,
        amountInvalid = hasAmount && Money.parseToMinor(amount, currency) == null,
        currencyInvalid = (hasAmount || hasLimit) && Money.currencyOrNull(currency) == null,
        cardNumberInvalid = isCard && !numberOk,
        cardExpiryInvalid = isCard && card.expiryMonth == null,
        cardLimitInvalid = hasLimit && Money.parseToMinor(card.limit, currency) == null,
    )
}

/** The form's card fields as they start when editing [this] card. */
fun Card.toCardForm(currency: String?): CardForm = CardForm(
    type = cardType,
    network = network,
    holder = holderName.orEmpty(),
    expiry = String.format(java.util.Locale.ROOT, "%02d%02d", expiryMonth, expiryYear % 100),
    statementDay = statementDay,
    dueDay = dueDay,
    limit = creditLimit?.let { Money.toInput(it, currency) }.orEmpty(),
    helpline = helplinePhone.orEmpty(),
)

/**
 * What the repository saves for a valid card form. [number] is the typed digits (copied into a
 * fresh array the repository wipes); "" keeps the stored number.
 */
fun DocumentForm.toCardInput(number: String, storedNetwork: CardNetwork?): CardInput {
    val credit = card.type == CardType.CREDIT
    val month = requireNotNull(card.expiryMonth)
    return CardInput(
        cardType = card.type,
        network = card.effectiveNetwork(number, storedNetwork),
        holderName = card.holder,
        number = number.takeIf { it.length >= CardNumberFormat.MIN_LENGTH }?.toCharArray(),
        last4 = number.takeIf { it.length == CardNumberFormat.LAST4_LENGTH },
        expiryMonth = month.monthValue,
        expiryYear = month.year,
        statementDay = card.statementDay.takeIf { credit },
        dueDay = card.dueDay.takeIf { credit },
        creditLimit = if (credit && card.limit.isNotBlank()) Money.parseToMinor(card.limit, currency) else null,
        helplinePhone = card.helpline,
    )
}

/** The form as it starts when editing [this] document. */
fun Document.toForm(defaultCurrency: String): DocumentForm = DocumentForm(
    title = title,
    categoryId = categoryId,
    provider = provider.orEmpty(),
    referenceNumber = referenceNumber.orEmpty(),
    issueDate = issueDate,
    expiryDate = expiryDate,
    amount = amount?.let { Money.toInput(it, currency) }.orEmpty(),
    currency = currency ?: defaultCurrency,
    notes = notes.orEmpty(),
    isFavorite = isFavorite,
    personId = personId,
)

/**
 * A [Document] from a valid form (call [validate] first). The amount and currency are only kept
 * when an amount was entered. Timestamps are set by the repository.
 */
fun DocumentForm.toDocument(id: Long, isCard: Boolean = false): Document {
    if (isCard) return toCardDocument(id)
    val minor = amount.takeIf { it.isNotBlank() }?.let { Money.parseToMinor(it, currency) }
    return Document(
        id = id,
        title = title,
        categoryId = requireNotNull(categoryId),
        provider = provider,
        referenceNumber = referenceNumber,
        issueDate = issueDate,
        expiryDate = expiryDate,
        amount = minor,
        currency = if (minor != null) currency else null,
        notes = notes,
        isFavorite = isFavorite,
        personId = personId,
    )
}

/**
 * A card's document (section 13): the expiry date is the last day of the expiry month, so reminders
 * and badges work unchanged; no reference number (it is indexed for search and shown in plain
 * text, so a card number must never go there), no amount or issue date. The currency stays for
 * the credit limit.
 */
private fun DocumentForm.toCardDocument(id: Long): Document {
    val hasLimit = card.type == CardType.CREDIT && card.limit.isNotBlank()
    return Document(
        id = id,
        title = title,
        categoryId = requireNotNull(categoryId),
        provider = provider,
        referenceNumber = null,
        issueDate = null,
        expiryDate = card.expiryMonth?.let(Card::expiryDateOf),
        amount = null,
        currency = if (hasLimit) currency else null,
        notes = notes,
        isFavorite = isFavorite,
        personId = personId,
    )
}

// --- SavedStateHandle persistence (rotation is covered by the ViewModel; this covers process death) ---

private const val PREFIX = "form_"
private const val KEY_PRESENT = PREFIX + "present"

internal fun SavedStateHandle.writeForm(form: DocumentForm) {
    this[PREFIX + "title"] = form.title
    this[PREFIX + "categoryId"] = form.categoryId
    this[PREFIX + "provider"] = form.provider
    this[PREFIX + "reference"] = form.referenceNumber
    this[PREFIX + "issueDate"] = form.issueDate?.toEpochDay()
    this[PREFIX + "expiryDate"] = form.expiryDate?.toEpochDay()
    this[PREFIX + "amount"] = form.amount
    this[PREFIX + "currency"] = form.currency
    this[PREFIX + "notes"] = form.notes
    this[PREFIX + "favorite"] = form.isFavorite
    this[PREFIX + "personId"] = form.personId
    // Section 13: the card fields, never the number.
    this[PREFIX + "cardType"] = form.card.type.name
    this[PREFIX + "cardNetwork"] = form.card.network?.name
    this[PREFIX + "cardHolder"] = form.card.holder
    this[PREFIX + "cardExpiry"] = form.card.expiry
    this[PREFIX + "cardStatementDay"] = form.card.statementDay
    this[PREFIX + "cardDueDay"] = form.card.dueDay
    this[PREFIX + "cardLimit"] = form.card.limit
    this[PREFIX + "cardHelpline"] = form.card.helpline
    this[KEY_PRESENT] = true
}

internal fun SavedStateHandle.readForm(): DocumentForm? {
    if (get<Boolean>(KEY_PRESENT) != true) return null
    return DocumentForm(
        title = get<String>(PREFIX + "title").orEmpty(),
        categoryId = get<Long>(PREFIX + "categoryId"),
        provider = get<String>(PREFIX + "provider").orEmpty(),
        referenceNumber = get<String>(PREFIX + "reference").orEmpty(),
        issueDate = get<Long>(PREFIX + "issueDate")?.let(LocalDate::ofEpochDay),
        expiryDate = get<Long>(PREFIX + "expiryDate")?.let(LocalDate::ofEpochDay),
        amount = get<String>(PREFIX + "amount").orEmpty(),
        currency = get<String>(PREFIX + "currency").orEmpty(),
        notes = get<String>(PREFIX + "notes").orEmpty(),
        isFavorite = get<Boolean>(PREFIX + "favorite") ?: false,
        personId = get<Long>(PREFIX + "personId"),
        card = CardForm(
            type = CardType.entries.firstOrNull { it.name == get<String>(PREFIX + "cardType") } ?: CardType.CREDIT,
            network = CardNetwork.entries.firstOrNull { it.name == get<String>(PREFIX + "cardNetwork") },
            holder = get<String>(PREFIX + "cardHolder").orEmpty(),
            expiry = get<String>(PREFIX + "cardExpiry").orEmpty(),
            statementDay = get<Int>(PREFIX + "cardStatementDay"),
            dueDay = get<Int>(PREFIX + "cardDueDay"),
            limit = get<String>(PREFIX + "cardLimit").orEmpty(),
            helpline = get<String>(PREFIX + "cardHelpline").orEmpty(),
        ),
    )
}
