package com.docvault.feature.documents.ui.detail

import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.docvault.core.datastore.SettingsRepository
import com.docvault.core.util.CardNumberFormat
import com.docvault.core.util.SensitiveClipboard
import com.docvault.feature.cards.domain.CardRepository
import com.docvault.feature.cards.domain.RevealResult
import com.docvault.feature.documents.domain.Attachment
import com.docvault.feature.documents.domain.DocumentDetails
import com.docvault.feature.documents.domain.DocumentRepository
import com.docvault.feature.money.domain.MoneyCategory
import com.docvault.feature.money.domain.MoneyKind
import com.docvault.feature.money.domain.MoneyRepository
import com.docvault.feature.money.domain.MoneyTransaction
import com.docvault.feature.money.domain.TransactionKind
import com.docvault.feature.money.ui.QuickAddRequest
import com.docvault.feature.reminders.domain.Reminder
import com.docvault.feature.reminders.domain.ReminderPreferencesRepository
import com.docvault.feature.reminders.domain.ReminderRepeat
import com.docvault.feature.reminders.domain.ReminderRepository
import com.docvault.feature.reminders.domain.ReminderType
import com.docvault.navigation.DocumentDetailRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.nio.CharBuffer
import java.time.LocalDate
import javax.inject.Inject

sealed interface DocumentDetailUiState {
    data object Loading : DocumentDetailUiState

    /** The document does not exist (deleted elsewhere, or a stale link). */
    data object NotFound : DocumentDetailUiState

    data class Content(val details: DocumentDetails) : DocumentDetailUiState
}

sealed interface DocumentDetailEvent {
    data class ReminderDeleted(val reminder: Reminder) : DocumentDetailEvent

    /** Section 13: the card key still needs the device PIN (Android 8–10 after a weak biometric). */
    data class CardNeedsCredential(val action: CardAction) : DocumentDetailEvent

    /** The card key stayed locked even after the PIN. */
    data object CardUnlockFailed : DocumentDetailEvent

    /** The card number was lost with the key (screen lock removed, D117). */
    data object CardNumberLost : DocumentDetailEvent

    data object CardNumberCopied : DocumentDetailEvent
}

/** What a card prompt was for. */
enum class CardAction { REVEAL, COPY }

@HiltViewModel
class DocumentDetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val documentRepository: DocumentRepository,
    private val reminderRepository: ReminderRepository,
    private val reminderPreferences: ReminderPreferencesRepository,
    private val cardRepository: CardRepository,
    private val clipboard: SensitiveClipboard,
    private val settingsRepository: SettingsRepository,
    private val moneyRepository: MoneyRepository,
) : ViewModel() {

    /** Section 17: "Record payment" is offered while Money is on. */
    val moneyEnabled: StateFlow<Boolean> = settingsRepository.settings.map { it.moneyEnabled }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    val documentId: Long = savedStateHandle.toRoute<DocumentDetailRoute>().documentId

    /** Section 17: the payments already linked to this document, newest first (D159). */
    val payments: StateFlow<List<MoneyTransaction>> = moneyRepository.observeByDocument(documentId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val uiState: StateFlow<DocumentDetailUiState> = documentRepository.observeDetails(documentId)
        .map { details ->
            // Deleting from this page closes it first (the NavHost deletes afterwards, D5).
            if (details != null) DocumentDetailUiState.Content(details) else DocumentDetailUiState.NotFound
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DocumentDetailUiState.Loading)

    /** Null while loading; see [ReminderPreferencesRepository.notificationPermissionAsked]. */
    val notificationPermissionAsked: StateFlow<Boolean?> = reminderPreferences.notificationPermissionAsked
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _events = Channel<DocumentDetailEvent>(Channel.BUFFERED)
    val events: Flow<DocumentDetailEvent> = _events.receiveAsFlow()

    /**
     * Section 13: the card's full number, grouped, while it is shown (30 s at most). Only this
     * on-screen text exists as a String; the digits read from the Keystore are wiped right away.
     */
    private val _revealedNumber = MutableStateFlow<String?>(null)
    val revealedNumber: StateFlow<String?> = _revealedNumber.asStateFlow()
    private var hideJob: Job? = null

    init {
        // A card's page checks that the card key still exists (screen lock removed → D117).
        viewModelScope.launch {
            val content = uiState.first { it !is DocumentDetailUiState.Loading } as? DocumentDetailUiState.Content
            if (content?.details?.card != null) cardRepository.checkKey()
        }
    }

    /**
     * Shows the full number for 30 s. Call right after the fingerprint / PIN prompt succeeded;
     * [afterCredential] is true once the system PIN screen was used as the fallback.
     */
    fun revealCardNumber(afterCredential: Boolean = false) = withCardNumber(CardAction.REVEAL, afterCredential) { digits ->
        val network = (uiState.value as? DocumentDetailUiState.Content)?.details?.card?.network
        _revealedNumber.value = CardNumberFormat.grouped(CharBuffer.wrap(digits), network)
        hideJob?.cancel()
        hideJob = viewModelScope.launch {
            delay(REVEAL_MS)
            _revealedNumber.value = null
        }
    }

    /** Copies the full number (marked sensitive, cleared after 60 s). Call right after the prompt. */
    fun copyCardNumber(label: String, afterCredential: Boolean = false) = withCardNumber(CardAction.COPY, afterCredential) { digits ->
        clipboard.copySecret(label, digits)
        _events.trySend(DocumentDetailEvent.CardNumberCopied)
    }

    /** Masks the number again (timer, leaving the screen or the app, the lock screen). */
    fun hideCardNumber() {
        hideJob?.cancel()
        hideJob = null
        _revealedNumber.value = null
    }

    private fun withCardNumber(action: CardAction, afterCredential: Boolean, use: (CharArray) -> Unit) {
        viewModelScope.launch {
            when (val result = cardRepository.revealNumber(documentId)) {
                is RevealResult.Number -> try {
                    use(result.digits)
                } finally {
                    result.digits.fill('0')
                }
                RevealResult.NeedsAuth -> _events.send(
                    if (afterCredential) DocumentDetailEvent.CardUnlockFailed else DocumentDetailEvent.CardNeedsCredential(action),
                )
                RevealResult.KeyLost -> _events.send(DocumentDetailEvent.CardNumberLost)
                RevealResult.NoNumber -> Unit
            }
        }
    }

    override fun onCleared() {
        hideCardNumber()
    }


    fun toggleFavorite() {
        val content = uiState.value as? DocumentDetailUiState.Content ?: return
        viewModelScope.launch {
            documentRepository.setFavorite(documentId, !content.details.document.isFavorite)
        }
    }

    /**
     * "Record payment" (section 17): quick add for this document with its amount (when it is in
     * Money's currency), today, its person and a matching expense category, linked to it.
     */
    suspend fun paymentRequest(): QuickAddRequest? {
        val details = (uiState.value as? DocumentDetailUiState.Content)?.details ?: return null
        val document = details.document
        val currency = settingsRepository.defaultCurrencyCode()
        val expenses = moneyRepository.observeCategories().first().filter { it.kind == MoneyKind.EXPENSE }
        val match = when (val key = details.category?.iconKey) {
            "shield" -> expenses.firstOrNull { it.systemKey == MoneyCategory.INSURANCE_KEY }
            else -> PAYMENT_CATEGORY_ICONS[key]?.let { icon -> expenses.firstOrNull { it.iconKey == icon } }
        }
        return QuickAddRequest(
            kind = TransactionKind.EXPENSE,
            amountMinor = document.amount?.takeIf { document.currency == null || document.currency.equals(currency, ignoreCase = true) },
            date = LocalDate.now(),
            personId = document.personId,
            categoryId = match?.id,
            documentId = document.id,
        )
    }

    /** A URI to hand to another app (a temporary decrypted copy), or null if the file can't be read. */
    suspend fun shareableUri(attachment: Attachment): Uri? =
        try {
            documentRepository.shareableUri(attachment)
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            null
        }

    /**
     * Adds a custom reminder ([existing] == null) or edits one. Moving it to another date makes it
     * fire again; changing only the message or repeat keeps whether it already fired.
     */
    fun saveCustomReminder(existing: Reminder?, date: LocalDate, message: String, repeat: ReminderRepeat) {
        val base = existing ?: Reminder(documentId = documentId, type = ReminderType.CUSTOM, triggerDate = date)
        val reminder = base.copy(
            triggerDate = date,
            message = message,
            repeat = repeat,
            lastFiredAt = if (existing != null && existing.triggerDate == date) existing.lastFiredAt else null,
        )
        viewModelScope.launch { reminderRepository.save(reminder) }
    }

    fun setReminderEnabled(reminder: Reminder, enabled: Boolean) {
        viewModelScope.launch { reminderRepository.setEnabled(reminder.id, enabled) }
    }

    fun deleteReminder(reminder: Reminder) {
        viewModelScope.launch {
            reminderRepository.delete(reminder)
            _events.send(DocumentDetailEvent.ReminderDeleted(reminder))
        }
    }

    fun undoDeleteReminder(reminder: Reminder) {
        viewModelScope.launch { reminderRepository.restore(reminder) }
    }

    fun onNotificationPermissionAsked() {
        viewModelScope.launch { reminderPreferences.setNotificationPermissionAsked() }
    }

    private companion object {
        /** How long a revealed card number stays on screen (section 13). */
        const val REVEAL_MS = 30_000L
    }
}

/**
 * Document category icon → money expense category icon, for "Record payment" (section 17): a
 * bill is usually a utility, a vehicle paper fuel & transport, and so on. Insurance matches the
 * system Insurance category instead.
 */
private val PAYMENT_CATEGORY_ICONS = mapOf(
    "receipt" to "bolt",
    "medical" to "medical",
    "car" to "car",
    "school" to "school",
    "home" to "home",
    "cart" to "cart",
)
