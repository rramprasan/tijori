package com.docvault.feature.cards.domain

import kotlinx.coroutines.flow.Flow

/**
 * Card details of documents in the "Cards" category (section 13).
 *
 * The full number is sealed with a Keystore key that needs a fingerprint or PIN for reading
 * (`CardNumberCipher`). Saving needs no prompt; reading ([revealNumber], [revealAll]) works only
 * within 30 s of one.
 */
interface CardRepository {

    fun observeCard(documentId: Long): Flow<Card?>

    /** Every card, by document id (list rows). */
    fun observeAll(): Flow<Map<Long, Card>>

    /**
     * Saves the card of [documentId] (a saved document), seals a new number, wipes [CardInput.number]
     * and keeps the credit card bill reminder in step with the due day.
     * @return false if a full number was given but couldn't be kept (no screen lock): only the
     *  last 4 digits were stored.
     */
    suspend fun save(documentId: Long, input: CardInput): Boolean

    /** Removes the card details and the bill reminder (the document left the Cards category). */
    suspend fun delete(documentId: Long)

    /** True if the phone has a screen lock, so full numbers can be kept. */
    fun canKeepFullNumbers(): Boolean

    /** Reads one card's full number. Call right after a fingerprint / PIN prompt. */
    suspend fun revealNumber(documentId: Long): RevealResult

    /** True if any card has a full number (a password backup then asks for a prompt first). */
    suspend fun hasFullNumbers(): Boolean

    /**
     * Every full number by document id, for a password backup. Null if the prompt window
     * has passed. The caller wipes the arrays.
     */
    suspend fun revealAll(): Map<Long, CharArray>?

    /** Days before a credit card bill is due for its reminder (3 / 5 / 7); moves every bill reminder. */
    suspend fun setBillReminderDaysBefore(days: Int)

    /**
     * Checks the card key; if it was lost (screen lock removed), marks every stored number for
     * re-entry (D117). Cheap; call when card screens open.
     */
    suspend fun checkKey()
}
