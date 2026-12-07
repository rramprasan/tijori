package com.docvault.feature.cards.data

import android.util.Log
import androidx.room.withTransaction
import com.docvault.core.database.AppDatabase
import com.docvault.core.datastore.SettingsRepository
import com.docvault.core.security.CardKeyLockedException
import com.docvault.core.security.CardKeyLostException
import com.docvault.core.security.CardNumberCipher
import com.docvault.core.util.CardNumberFormat
import com.docvault.feature.cards.domain.Card
import com.docvault.feature.cards.domain.CardInput
import com.docvault.feature.cards.domain.CardNumberState
import com.docvault.feature.cards.domain.CardRepository
import com.docvault.feature.cards.domain.CardType
import com.docvault.feature.cards.domain.RevealResult
import com.docvault.feature.reminders.data.ReminderScheduler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.security.GeneralSecurityException
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class CardRepositoryImpl @Inject constructor(
    private val database: AppDatabase,
    private val cardDao: CardDao,
    private val cipher: CardNumberCipher,
    private val reminderScheduler: ReminderScheduler,
    private val settingsRepository: SettingsRepository,
) : CardRepository {

    /** Key checks and their "mark lost" step must not interleave. */
    private val keyMutex = Mutex()

    override fun observeCard(documentId: Long): Flow<Card?> = cardDao.observeByDocument(documentId).map { it?.toDomain() }

    override fun observeAll(): Flow<Map<Long, Card>> =
        cardDao.observeAll().map { rows -> rows.associate { it.documentId to it.toDomain() } }

    override suspend fun save(documentId: Long, input: CardInput): Boolean = withContext(Dispatchers.IO) {
        val existing = cardDao.getByDocument(documentId)
        var keptFull = true
        val number = input.number
        val sealed: ByteArray?
        val last4: String
        if (number != null && number.size >= CardNumberFormat.MIN_LENGTH) {
            try {
                last4 = String(number, number.size - CardNumberFormat.LAST4_LENGTH, CardNumberFormat.LAST4_LENGTH)
                checkKey()
                sealed = try {
                    cipher.seal(number)
                } catch (e: GeneralSecurityException) {
                    Log.w(TAG, "Could not seal the card number", e)
                    null
                }
                if (sealed == null) keptFull = false
            } finally {
                number.fill('0')
            }
        } else if (!input.last4.isNullOrEmpty()) {
            // Only the last 4 typed: a full number stored before is replaced.
            number?.fill('0')
            sealed = null
            last4 = input.last4
        } else {
            number?.fill('0')
            sealed = existing?.numberSealed
            last4 = existing?.last4 ?: ""
        }
        val credit = input.cardType == CardType.CREDIT
        val entity = CardDetailsEntity(
            documentId = documentId,
            cardType = input.cardType,
            network = input.network,
            holderName = input.holderName?.trim()?.takeIf { it.isNotEmpty() },
            last4 = last4,
            numberSealed = sealed,
            expiryMonth = input.expiryMonth,
            expiryYear = input.expiryYear,
            statementDay = input.statementDay.takeIf { credit },
            dueDay = input.dueDay.takeIf { credit },
            creditLimit = input.creditLimit.takeIf { credit },
            helplinePhone = input.helplinePhone?.trim()?.takeIf { it.isNotEmpty() },
        )
        database.withTransaction {
            cardDao.upsert(entity)
            reminderScheduler.syncCardBillReminder(documentId, entity.dueDay)
        }
        keptFull
    }

    override suspend fun delete(documentId: Long) {
        database.withTransaction {
            cardDao.deleteByDocument(documentId)
            reminderScheduler.syncCardBillReminder(documentId, dueDay = null)
        }
    }

    override fun canKeepFullNumbers(): Boolean = cipher.isDeviceSecure()

    override suspend fun revealNumber(documentId: Long): RevealResult = withContext(Dispatchers.IO) {
        val sealed = cardDao.getByDocument(documentId)?.numberSealed ?: return@withContext RevealResult.NoNumber
        if (CardNumberCipher.isLostMarker(sealed)) return@withContext RevealResult.KeyLost
        try {
            RevealResult.Number(cipher.unseal(sealed))
        } catch (_: CardKeyLockedException) {
            RevealResult.NeedsAuth
        } catch (e: CardKeyLostException) {
            Log.w(TAG, "Card number can't be opened", e)
            onUnsealFailed(documentId)
            RevealResult.KeyLost
        }
    }

    override suspend fun hasFullNumbers(): Boolean = cardDao.hasSealedNumbers()

    override suspend fun revealAll(): Map<Long, CharArray>? = withContext(Dispatchers.IO) {
        val result = HashMap<Long, CharArray>()
        for (card in cardDao.getAll()) {
            val sealed = card.numberSealed ?: continue
            if (CardNumberCipher.isLostMarker(sealed)) continue
            try {
                result[card.documentId] = cipher.unseal(sealed)
            } catch (_: CardKeyLockedException) {
                result.values.forEach { it.fill('0') }
                return@withContext null
            } catch (e: CardKeyLostException) {
                Log.w(TAG, "Card number of ${card.documentId} can't be opened", e)
                onUnsealFailed(card.documentId)
            }
        }
        result
    }

    override suspend fun checkKey() {
        withContext(Dispatchers.IO) {
            keyMutex.withLock {
                when (cipher.keyState()) {
                    CardNumberCipher.KeyState.READY -> Unit
                    CardNumberCipher.KeyState.MISSING -> markAllLost()
                    CardNumberCipher.KeyState.INVALIDATED, CardNumberCipher.KeyState.NO_SCREEN_LOCK -> {
                        markAllLost()
                        cipher.deleteKey()
                    }
                }
            }
        }
    }

    /** Sets how many days before a bill is due its reminder comes, and moves every bill reminder. */
    override suspend fun setBillReminderDaysBefore(days: Int) {
        settingsRepository.setCardBillDaysBefore(days)
        database.withTransaction {
            cardDao.getWithDueDay().forEach { reminderScheduler.syncCardBillReminder(it.documentId, it.dueDay) }
        }
    }

    /** One number couldn't be opened: if the key itself is fine, only that number is broken. */
    private suspend fun onUnsealFailed(documentId: Long) {
        checkKey()
        val card = cardDao.getByDocument(documentId) ?: return
        if (card.numberSealed != null && !CardNumberCipher.isLostMarker(card.numberSealed)) {
            cardDao.upsert(card.copy(numberSealed = CardNumberCipher.LOST_MARKER))
        }
    }

    private suspend fun markAllLost() {
        if (cardDao.hasSealedNumbers()) {
            Log.w(TAG, "Card key lost: card numbers must be entered again")
            cardDao.markSealedNumbersLost(CardNumberCipher.LOST_MARKER)
        }
    }

    private companion object {
        const val TAG = "CardRepository"
    }
}

internal fun CardDetailsEntity.toDomain(): Card = Card(
    documentId = documentId,
    cardType = cardType,
    network = network,
    holderName = holderName,
    last4 = last4,
    numberState = when {
        numberSealed == null -> CardNumberState.LAST4_ONLY
        CardNumberCipher.isLostMarker(numberSealed) -> CardNumberState.NEEDS_REENTRY
        else -> CardNumberState.FULL
    },
    expiryMonth = expiryMonth,
    expiryYear = expiryYear,
    statementDay = statementDay,
    dueDay = dueDay,
    creditLimit = creditLimit,
    helplinePhone = helplinePhone,
)
