package com.docvault.feature.cards.domain

import java.time.LocalDate
import java.time.YearMonth

enum class CardType { CREDIT, DEBIT, PREPAID }

/** Written as text on the card face; no logos (they're trademarks). */
enum class CardNetwork { VISA, MASTERCARD, RUPAY, AMEX, DINERS, DISCOVER, OTHER }

/** What is stored of the full card number (section 13). */
enum class CardNumberState {
    /** The full number is sealed by the card key; reading it needs a fingerprint or PIN. */
    FULL,

    /** Only the last 4 digits were given, or the phone had no screen lock when the card was saved. */
    LAST4_ONLY,

    /** The full number was lost with the card key (screen lock removed, D117): enter it again. */
    NEEDS_REENTRY,
}

/**
 * A credit, debit or prepaid card: the details of a document in the "Cards" category.
 * Title, bank (provider), notes, currency and favorite stay on the document; its expiry date is the
 * last day of the expiry month, so expiry reminders and badges work as for any document.
 *
 * Never holds the full number: that is read on demand through [CardRepository.revealNumber].
 *
 * @property dueDay credit cards only: 1–28, or [LAST_DAY_OF_MONTH] (D116).
 * @property creditLimit minor units, in the document's currency (D6).
 */
data class Card(
    val documentId: Long,
    val cardType: CardType,
    val network: CardNetwork,
    val holderName: String?,
    val last4: String,
    val numberState: CardNumberState,
    val expiryMonth: Int,
    val expiryYear: Int,
    val statementDay: Int? = null,
    val dueDay: Int? = null,
    val creditLimit: Long? = null,
    val helplinePhone: String? = null,
) {
    val expiry: YearMonth get() = YearMonth.of(expiryYear, expiryMonth)

    val hasFullNumber: Boolean get() = numberState == CardNumberState.FULL

    companion object {
        /** [dueDay] value for "Last day of month" (D116). */
        const val LAST_DAY_OF_MONTH = 31

        /** Due / statement days offered: 1–28 plus [LAST_DAY_OF_MONTH]. */
        val DAY_CHOICES: List<Int> = (1..28).toList() + LAST_DAY_OF_MONTH

        /** The document's expiry date for a card expiring in [expiry]: its last day. */
        fun expiryDateOf(expiry: YearMonth): LocalDate = expiry.atEndOfMonth()
    }
}

/**
 * What the edit form saves. [number] is the full number typed this time (digits only; wiped by
 * the repository after sealing), or null to keep the stored one. [last4] is used when no full
 * number is given (only the last 4 typed, or none: then the stored ones stay).
 */
class CardInput(
    val cardType: CardType,
    val network: CardNetwork,
    val holderName: String?,
    val number: CharArray?,
    val last4: String?,
    val expiryMonth: Int,
    val expiryYear: Int,
    val statementDay: Int?,
    val dueDay: Int?,
    val creditLimit: Long?,
    val helplinePhone: String?,
)

/** Result of reading full card numbers. */
sealed interface RevealResult {
    /** [digits] belong to the caller, who must wipe them (`fill('0')`) when done. */
    class Number(val digits: CharArray) : RevealResult

    /** The fingerprint / PIN window has passed (or never opened): prompt, then try again. */
    data object NeedsAuth : RevealResult

    /** No full number stored for this card. */
    data object NoNumber : RevealResult

    /** The card key is gone (screen lock removed); numbers were marked for re-entry (D117). */
    data object KeyLost : RevealResult
}
