package com.docvault.feature.cards.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.PrimaryKey
import com.docvault.feature.cards.domain.CardNetwork
import com.docvault.feature.cards.domain.CardType
import com.docvault.feature.documents.data.DocumentEntity

/**
 * The card details of a document in the "Cards" category (section 13), 1:1 with the document.
 * The full number is never stored in plain text, not even in this encrypted database:
 * [numberSealed] is sealed by `CardNumberCipher` with a key that needs a fingerprint or PIN.
 */
@Entity(
    tableName = "card_details",
    foreignKeys = [
        ForeignKey(
            entity = DocumentEntity::class,
            parentColumns = ["id"],
            childColumns = ["documentId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class CardDetailsEntity(
    @PrimaryKey val documentId: Long,
    val cardType: CardType,
    val network: CardNetwork,
    val holderName: String?,
    /** Shown everywhere; never needs the second lock. */
    val last4: String,
    /** Sealed full number; null = last 4 only; a 1-byte marker = lost with the key (D117). */
    val numberSealed: ByteArray?,
    /** 1..12 */
    val expiryMonth: Int,
    /** 4 digits */
    val expiryYear: Int,
    /** Credit only. */
    val statementDay: Int?,
    /** Credit only; 1..28, or 31 = last day of month (D116). */
    val dueDay: Int?,
    /** Minor units, currency = documents.currency (D6). */
    val creditLimit: Long?,
    /** The bank's "block my card" number. */
    val helplinePhone: String?,
) {
    // ByteArray needs content equality for Room's change checks and for tests of equality.
    override fun equals(other: Any?): Boolean = other is CardDetailsEntity &&
        documentId == other.documentId && cardType == other.cardType && network == other.network &&
        holderName == other.holderName && last4 == other.last4 &&
        (numberSealed?.contentEquals(other.numberSealed) ?: (other.numberSealed == null)) &&
        expiryMonth == other.expiryMonth && expiryYear == other.expiryYear &&
        statementDay == other.statementDay && dueDay == other.dueDay &&
        creditLimit == other.creditLimit && helplinePhone == other.helplinePhone

    override fun hashCode(): Int {
        var result = documentId.hashCode()
        result = 31 * result + last4.hashCode()
        result = 31 * result + (numberSealed?.contentHashCode() ?: 0)
        result = 31 * result + expiryYear * 13 + expiryMonth
        return result
    }
}
