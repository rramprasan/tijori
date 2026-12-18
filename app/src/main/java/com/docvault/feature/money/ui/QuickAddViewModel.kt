package com.docvault.feature.money.ui

import android.app.Activity
import android.content.Context
import android.content.IntentSender
import android.net.Uri
import androidx.activity.result.ActivityResult
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.docvault.R
import com.docvault.core.datastore.SettingsRepository
import com.docvault.core.files.FileImportException
import com.docvault.core.files.PendingFile
import com.docvault.core.ocr.DocumentTextParser
import com.docvault.core.scanner.DocumentScanner
import com.docvault.core.util.Money
import com.docvault.feature.categories.domain.Category
import com.docvault.feature.categories.domain.CategoryRepository
import com.docvault.feature.documents.domain.Document
import com.docvault.feature.documents.domain.DocumentRepository
import com.docvault.feature.documents.domain.PendingFilesRepository
import com.docvault.feature.money.domain.CardBill
import com.docvault.feature.money.domain.CardBillRepository
import com.docvault.feature.money.domain.CardBills
import com.docvault.feature.money.domain.Commitment
import com.docvault.feature.money.domain.CommitmentRepository
import com.docvault.feature.money.domain.LoanInstallment
import com.docvault.feature.money.domain.LoanRepository
import com.docvault.feature.money.domain.MoneyCategory
import com.docvault.feature.money.domain.MoneyDue
import com.docvault.feature.money.domain.MoneyRepository
import com.docvault.feature.money.domain.MoneyTransaction
import com.docvault.feature.money.domain.TransactionKind
import com.docvault.feature.money.work.BudgetChecker
import com.docvault.feature.money.work.MoneyDueChecker
import com.docvault.feature.people.domain.Person
import com.docvault.feature.people.domain.PersonRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import javax.inject.Inject

/**
 * What the quick add sheet opens with (section 17): a new transaction (defaults), an existing one
 * to edit ([transactionId]), "Record payment" from a document ([documentId] and its facts), or
 * "Mark paid" for a due of a bill ([due], part B), which brings everything else with it.
 */
data class QuickAddRequest(
    val transactionId: Long? = null,
    val kind: TransactionKind = TransactionKind.EXPENSE,
    val amountMinor: Long? = null,
    val date: LocalDate? = null,
    val personId: Long? = null,
    val categoryId: Long? = null,
    val documentId: Long? = null,
    val note: String? = null,
    val due: DueRef? = null,
)

/**
 * One due: of a bill, by its commitment and date, the EMI of a loan ([loanDocumentId], part C), or a
 * card's statement ([cardDocumentId] and [statementDate], part D).
 */
data class DueRef(
    val commitmentId: Long,
    val dueDate: LocalDate,
    val loanDocumentId: Long? = null,
    val cardDocumentId: Long? = null,
    val statementDate: LocalDate? = null,
) {
    /** A bill's own payment, which carries its commitment. */
    val isCommitment: Boolean get() = loanDocumentId == null && cardDocumentId == null
}

fun MoneyDue.toRef() = cardBill?.toRef() ?: DueRef(commitment.id, dueDate, loanDocumentId)

fun CardBill.toRef() = DueRef(
    commitmentId = CardBills.billId(card.documentId),
    dueDate = dueDate,
    cardDocumentId = card.documentId,
    statementDate = statementDate,
)

/**
 * The due that "Mark paid" settles.
 * @property lastAmountMinor what was paid last time, the hint for a bill that varies.
 * @property emi how it splits when it is an EMI.
 * @property cardBill the statement when it is a card's bill.
 */
data class DueToPay(
    val ref: DueRef,
    val bill: Commitment,
    val lastAmountMinor: Long? = null,
    val emi: LoanInstallment? = null,
    val cardBill: CardBill? = null,
)

/** The sheet's fields. [amount] is the typed text; [documentId] links a bill / receipt document. */
data class QuickAddForm(
    val id: Long = 0,
    val kind: TransactionKind = TransactionKind.EXPENSE,
    val amount: String = "",
    val currencyCode: String = "",
    val categoryId: Long? = null,
    val accountId: Long? = null,
    val toAccountId: Long? = null,
    val date: LocalDate = LocalDate.now(),
    val personId: Long? = null,
    val note: String = "",
    val documentId: Long? = null,
    val documentTitle: String? = null,
    val createdAt: Instant = Instant.EPOCH,
    /** "Mark paid" (part B): the due this payment settles. */
    val due: DueToPay? = null,
    /** An entry that pays a bill, a loan or a card keeps its kind. */
    val paysBill: Boolean = false,
    /** An entry that pays back a loan or a card's bill keeps its link to it: without it that would be unpaid. */
    val keepsDocument: Boolean = false,
)

enum class QuickAddError { AMOUNT, ACCOUNTS_MISSING, ACCOUNTS_SAME }

/** What the receipt's text suggests (section 12, D98): each is applied only when tapped. */
data class ReceiptSuggestions(
    val amountMinor: Long? = null,
    val date: LocalDate? = null,
    val shop: String? = null,
) {
    val isEmpty: Boolean get() = amountMinor == null && date == null && shop == null
}

data class QuickAddUiState(
    val open: Boolean = false,
    val isEdit: Boolean = false,
    val form: QuickAddForm = QuickAddForm(),
    val errors: Set<QuickAddError> = emptySet(),
    /** Categories of the form's kind, most used in the last 90 days first. */
    val categories: List<MoneyCategory> = emptyList(),
    val paidWith: List<PaidWithOption> = emptyList(),
    val people: List<Person> = emptyList(),
    val receiptFiles: List<PendingFile> = emptyList(),
    val readingReceipt: Boolean = false,
    val suggestions: ReceiptSuggestions = ReceiptSuggestions(),
    val scannerAvailable: Boolean = false,
    val saving: Boolean = false,
    val accountDraft: AccountDraft? = null,
) {
    /** The account name for an id (the form's labels may be archived ones on an old transaction). */
    fun accountName(id: Long?): String? = id?.let { wanted -> paidWith.firstOrNull { it.accountId == wanted }?.name }
}

sealed interface QuickAddEvent {
    /** Saved: play the seal, then close ([addAnother] false) or start a new one. */
    data class Saved(val addAnother: Boolean, val failures: List<FileImportException>) : QuickAddEvent
    data class FileErrors(val failures: List<FileImportException>) : QuickAddEvent
    /** Save was tapped without a valid amount. */
    data object AmountMissing : QuickAddEvent
    data object CameraUnavailable : QuickAddEvent
    data object ScannerFailed : QuickAddEvent
}

/**
 * The quick add sheet (section 17, "aim for 3 taps"): amount, category, save. Hosted by the
 * Money tab, a transaction's page (edit) and a document's page ("Record payment"); each host
 * gets its own instance and calls [open]. "Mark paid" is the same sheet with the bill's fields
 * filled and hidden (part B).
 *
 * A receipt (scan, photo or file) is staged while the sheet is open; on save it becomes a Bills
 * document for the same person, linked to the transaction (D144), and its text suggests the
 * amount, date and shop (D98).
 */
@HiltViewModel
class QuickAddViewModel @Inject constructor(
    private val savedStateHandle: SavedStateHandle,
    @param:ApplicationContext private val context: Context,
    private val moneyRepository: MoneyRepository,
    private val settingsRepository: SettingsRepository,
    private val documentRepository: DocumentRepository,
    private val categoryRepository: CategoryRepository,
    private val pendingFilesRepository: PendingFilesRepository,
    private val documentScanner: DocumentScanner,
    private val commitmentRepository: CommitmentRepository,
    private val loanRepository: LoanRepository,
    private val cardBillRepository: CardBillRepository,
    private val dueChecker: MoneyDueChecker,
    private val budgetChecker: BudgetChecker,
    private val paidWith: PaidWithChoices,
    personRepository: PersonRepository,
) : ViewModel() {

    private val sheet = FormState(SheetState())
    private val scannerAvailable = documentScanner.isAvailable()

    private data class SheetState(
        val open: Boolean = false,
        val isEdit: Boolean = false,
        val form: QuickAddForm = QuickAddForm(),
        val errors: Set<QuickAddError> = emptySet(),
        val categoryOrder: List<Long> = emptyList(),
        val receiptIds: List<String> = emptyList(),
        val scanPdfId: String? = null,
        val readingReceipt: Boolean = false,
        val suggestions: ReceiptSuggestions = ReceiptSuggestions(),
        val saving: Boolean = false,
        val accountDraft: AccountDraft? = null,
    )

    private val lookups = combine(
        moneyRepository.observeCategories(),
        paidWith.choices,
        personRepository.observeAll(),
        pendingFilesRepository.pending,
        ::Lookups,
    )

    private data class Lookups(
        val categories: List<MoneyCategory>,
        val paidWith: PaidWithChoices.Choices,
        val people: List<Person>,
        val pending: List<PendingFile>,
    )

    val uiState: StateFlow<QuickAddUiState> = combine(sheet.flow, lookups) { state, lookups ->
        val form = state.form
        val kindCategories = form.kind.categoryKind?.let { kind -> lookups.categories.filter { it.kind == kind } }.orEmpty()
        val order = state.categoryOrder.withIndex().associate { (index, id) -> id to index }
        val pendingById = lookups.pending.associateBy { it.id }
        QuickAddUiState(
            open = state.open,
            isEdit = state.isEdit,
            form = form,
            errors = state.errors,
            categories = kindCategories.sortedWith(compareBy<MoneyCategory> { order[it.id] ?: Int.MAX_VALUE }.thenBy { it.sortOrder }),
            paidWith = lookups.paidWith.options(setOfNotNull(form.accountId, form.toAccountId)),
            people = lookups.people,
            receiptFiles = state.receiptIds.mapNotNull(pendingById::get),
            readingReceipt = state.readingReceipt,
            suggestions = state.suggestions,
            scannerAvailable = scannerAvailable,
            saving = state.saving,
            accountDraft = state.accountDraft,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), QuickAddUiState(scannerAvailable = scannerAvailable))

    /** [state] with the fields as typed right now (see [FormState]). Call it in composition. */
    fun typed(state: QuickAddUiState): QuickAddUiState = sheet.value.let { state.copy(form = it.form, accountDraft = it.accountDraft) }

    private val _events = Channel<QuickAddEvent>(Channel.BUFFERED)
    val events: Flow<QuickAddEvent> = _events.receiveAsFlow()

    // --- Opening and closing ---

    fun open(request: QuickAddRequest = QuickAddRequest()) {
        viewModelScope.launch {
            val currency = settingsRepository.defaultCurrencyCode()
            val existing = request.transactionId?.let { moneyRepository.getTransaction(it) }
            val form = if (request.due != null) {
                // The bill was deleted meanwhile: nothing to pay.
                dueForm(request.due) ?: return@launch
            } else if (existing != null) {
                val paysCard = existing.documentId?.let { CardBills.isMarkedPayment(existing, it) } == true
                QuickAddForm(
                    id = existing.id,
                    kind = existing.kind,
                    amount = Money.toInput(existing.amountMinor, existing.currencyCode),
                    currencyCode = existing.currencyCode,
                    categoryId = existing.categoryId,
                    accountId = existing.accountId,
                    toAccountId = existing.toAccountId,
                    date = existing.date,
                    personId = existing.personId,
                    note = existing.note.orEmpty(),
                    documentId = existing.documentId,
                    documentTitle = existing.documentId?.let { documentRepository.getById(it) }?.title,
                    createdAt = existing.createdAt,
                    paysBill = existing.commitmentId != null || existing.principalMinor != null || paysCard,
                    keepsDocument = paysCard || (existing.principalMinor != null && existing.documentId != null),
                )
            } else {
                val document = request.documentId?.let { documentRepository.getById(it) }
                QuickAddForm(
                    kind = request.kind,
                    amount = request.amountMinor?.let { Money.toInput(it, currency) }.orEmpty(),
                    currencyCode = currency,
                    categoryId = request.categoryId,
                    accountId = moneyRepository.lastUsedAccountId(request.kind) ?: paidWith.firstPickable(),
                    date = request.date ?: LocalDate.now(),
                    personId = request.personId,
                    note = request.note.orEmpty(),
                    documentId = document?.id,
                    documentTitle = document?.title,
                )
            }
            sheet.value = SheetState(
                open = true,
                isEdit = existing != null,
                form = form,
                categoryOrder = moneyRepository.mostUsedCategoryIds(form.kind),
            )
        }
    }

    /** The sheet is gone (swiped away, Cancel, or after saving): staged receipt files are dropped. */
    fun close() {
        val state = sheet.value
        sheet.value = SheetState()
        savedStateHandle.remove<String>(KEY_CAPTURE_PATH)
        dropStaged(state)
    }

    private fun dropStaged(state: SheetState) {
        val byId = pendingFilesRepository.pending.value.associateBy { it.id }
        val files = (state.receiptIds + listOfNotNull(state.scanPdfId)).mapNotNull(byId::get)
        if (files.isNotEmpty()) viewModelScope.launch { pendingFilesRepository.remove(files) }
    }

    /** "Mark paid": the payment as the app would record it by itself, with the amount left open when it varies. */
    private suspend fun dueForm(ref: DueRef): QuickAddForm? {
        if (ref.cardDocumentId != null && ref.statementDate != null) return cardBillForm(ref, ref.cardDocumentId, ref.statementDate)
        val emi = ref.loanDocumentId?.let { documentId ->
            loanRepository.getDuesUntil(ref.dueDate, LocalDate.now()).firstOrNull { it.loanDocumentId == documentId && it.dueDate == ref.dueDate }
                ?: return null
        }
        val bill = emi?.commitment ?: commitmentRepository.getCommitment(ref.commitmentId) ?: return null
        return QuickAddForm(
            kind = TransactionKind.EXPENSE,
            amount = bill.fixedAmountMinor?.let { Money.toInput(it, bill.currencyCode) }.orEmpty(),
            currencyCode = bill.currencyCode,
            categoryId = bill.categoryId,
            accountId = bill.accountId ?: moneyRepository.lastUsedAccountId(TransactionKind.EXPENSE) ?: paidWith.firstPickable(),
            date = LocalDate.now(),
            personId = bill.personId,
            note = bill.title,
            documentId = bill.documentId,
            due = DueToPay(
                ref = ref,
                bill = bill,
                lastAmountMinor = if (emi == null) commitmentRepository.lastPayment(bill.id)?.amountMinor else null,
                emi = emi?.emi,
            ),
        )
    }

    /**
     * A card's bill (part D): a transfer to the card, as its spending is recorded already, or an
     * expense when the card counts the payment as spending (D142).
     */
    private suspend fun cardBillForm(ref: DueRef, cardDocumentId: Long, statementDate: LocalDate): QuickAddForm? {
        val due = cardBillRepository.getBill(cardDocumentId, statementDate)?.takeIf { it.isOpen } ?: return null
        val cardBill = due.cardBill ?: return null
        val bill = due.commitment
        val isSpending = cardBill.card.paymentIsSpending
        val cardAccount = cardBillRepository.accountOf(cardDocumentId)
        return QuickAddForm(
            kind = if (isSpending) TransactionKind.EXPENSE else TransactionKind.TRANSFER,
            amount = bill.fixedAmountMinor?.let { Money.toInput(it, bill.currencyCode) }.orEmpty(),
            currencyCode = bill.currencyCode,
            categoryId = if (isSpending) cardBillRepository.cardBillCategoryId() else null,
            // A card isn't paid with itself.
            accountId = listOfNotNull(
                cardBillRepository.lastPaidFrom(cardDocumentId),
                moneyRepository.lastUsedAccountId(TransactionKind.TRANSFER),
                moneyRepository.lastUsedAccountId(TransactionKind.EXPENSE),
                paidWith.firstPickable(),
            ).firstOrNull { it != cardAccount },
            toAccountId = cardAccount.takeIf { !isSpending },
            date = LocalDate.now(),
            personId = bill.personId,
            note = bill.title,
            documentId = cardDocumentId,
            due = DueToPay(ref = ref, bill = bill, cardBill = cardBill),
        )
    }

    // --- Fields ---

    fun updateForm(transform: (QuickAddForm) -> QuickAddForm) {
        sheet.update { it.copy(form = transform(it.form), errors = emptySet()) }
    }

    fun setKind(kind: TransactionKind) {
        val current = sheet.value.form
        if (current.kind == kind) return
        viewModelScope.launch {
            val order = moneyRepository.mostUsedCategoryIds(kind)
            val account = if (kind == TransactionKind.TRANSFER) current.accountId else current.accountId ?: moneyRepository.lastUsedAccountId(kind)
            sheet.update {
                it.copy(
                    form = it.form.copy(
                        kind = kind,
                        // A category belongs to one kind (income or expense); a transfer has none.
                        categoryId = null,
                        accountId = account,
                        toAccountId = null,
                    ),
                    categoryOrder = order,
                    errors = emptySet(),
                )
            }
        }
    }

    /** Picks a "Paid with" choice; a saved card gets its label first. [to] = the transfer's other side. */
    fun pickAccount(option: PaidWithOption, to: Boolean = false) {
        viewModelScope.launch {
            val id = paidWith.accountId(option) ?: return@launch
            updateForm { form -> if (to) form.copy(toAccountId = id) else form.copy(accountId = id) }
        }
    }

    fun unlinkDocument() = updateForm { it.copy(documentId = null, documentTitle = null) }

    // --- New "Paid with" label from the sheet ---

    fun startAddAccount(forTransferTo: Boolean = false) =
        sheet.update { it.copy(accountDraft = AccountDraft(forTransferTo = forTransferTo)) }

    fun updateAccountDraft(transform: (AccountDraft) -> AccountDraft) =
        sheet.update { state -> state.copy(accountDraft = state.accountDraft?.let(transform)?.copy(error = null)) }

    fun dismissAccountDraft() = sheet.update { it.copy(accountDraft = null) }

    /** Adds the label and picks it (the transfer's "to" side when the draft says so). */
    fun saveAccountDraft() {
        val draft = sheet.value.accountDraft ?: return
        viewModelScope.launch {
            val error = paidWith.add(draft) { id ->
                sheet.update { state ->
                    val form = if (draft.forTransferTo) state.form.copy(toAccountId = id) else state.form.copy(accountId = id)
                    state.copy(accountDraft = null, form = form, errors = emptySet())
                }
            }
            if (error != null) sheet.update { it.copy(accountDraft = draft.copy(error = error)) }
        }
    }

    // --- Receipt (D144) ---

    fun onFilesPicked(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val result = pendingFilesRepository.stage(uris)
            addReceiptFiles(result.staged)
            if (result.failures.isNotEmpty()) _events.send(QuickAddEvent.FileErrors(result.failures))
        }
    }

    /** The camera target, remembered across process death. Returns the URI for TakePicture. */
    fun prepareCapture(): Uri {
        val target = pendingFilesRepository.newCameraTarget()
        savedStateHandle[KEY_CAPTURE_PATH] = target.path
        return target.uri
    }

    fun onCaptureResult(success: Boolean) {
        val path = savedStateHandle.remove<String>(KEY_CAPTURE_PATH) ?: return
        viewModelScope.launch {
            try {
                pendingFilesRepository.completeCameraCapture(path, success)?.let { addReceiptFiles(listOf(it)) }
            } catch (e: FileImportException) {
                _events.send(QuickAddEvent.FileErrors(listOf(e)))
            }
        }
    }

    fun onCameraUnavailable() {
        onCaptureResult(success = false)
        viewModelScope.launch { _events.send(QuickAddEvent.CameraUnavailable) }
    }

    suspend fun scannerIntent(activity: Activity): IntentSender? = documentScanner.startIntent(activity)

    fun onScannerFailed() {
        viewModelScope.launch { _events.send(QuickAddEvent.ScannerFailed) }
    }

    fun onScanResult(result: ActivityResult) {
        val scan = documentScanner.parseResult(result) ?: return
        viewModelScope.launch {
            val staged = pendingFilesRepository.stageScan(scan)
            // A new scan replaces an earlier scanner PDF (its pages stay in the list).
            sheet.value.scanPdfId?.let { old -> pendingFilesRepository.pending.value.firstOrNull { it.id == old } }
                ?.let { pendingFilesRepository.remove(listOf(it)) }
            sheet.update { it.copy(scanPdfId = staged.pdf?.id) }
            addReceiptFiles(staged.pages)
            if (staged.failures.isNotEmpty()) _events.send(QuickAddEvent.FileErrors(staged.failures))
        }
    }

    fun removeReceipt() {
        val state = sheet.value
        sheet.update { it.copy(receiptIds = emptyList(), scanPdfId = null, suggestions = ReceiptSuggestions(), readingReceipt = false) }
        dropStaged(state)
    }

    private fun addReceiptFiles(files: List<PendingFile>) {
        if (files.isEmpty()) return
        val hadFiles = sheet.value.receiptIds.isNotEmpty()
        sheet.update { it.copy(receiptIds = (it.receiptIds + files.map(PendingFile::id)).distinct()) }
        // The first file of a receipt holds the total; later pages rarely add anything.
        if (!hadFiles) readReceipt(files.first())
    }

    private fun readReceipt(file: PendingFile) {
        if (!file.isImage && !file.isPdf) return
        sheet.update { it.copy(readingReceipt = true) }
        viewModelScope.launch {
            try {
                val text = pendingFilesRepository.readText(file)
                val parsed = DocumentTextParser.parse(text)
                val currency = sheet.value.form.currencyCode
                val today = LocalDate.now()
                val suggestions = ReceiptSuggestions(
                    amountMinor = parsed.amount
                        ?.takeIf { parsed.currency == null || parsed.currency == currency }
                        ?.let { Money.parseToMinor(it, currency) }
                        ?.takeIf { it > 0 },
                    // A receipt's date is its issue date; an unlabelled one may come back as the "expiry".
                    date = (parsed.issueDate ?: parsed.expiryDate)?.takeIf { !it.isAfter(today) },
                    shop = parsed.provider,
                )
                sheet.update { it.copy(suggestions = suggestions) }
            } finally {
                sheet.update { it.copy(readingReceipt = false) }
            }
        }
    }

    fun useSuggestedAmount() = sheet.value.suggestions.amountMinor?.let { minor ->
        updateForm { it.copy(amount = Money.toInput(minor, it.currencyCode)) }
    }

    fun useSuggestedDate() = sheet.value.suggestions.date?.let { date -> updateForm { it.copy(date = date) } }

    fun useSuggestedShop() = sheet.value.suggestions.shop?.let { shop -> updateForm { it.copy(note = shop) } }

    // --- Saving ---

    fun save(addAnother: Boolean = false) {
        val state = sheet.value
        if (state.saving || !state.open) return
        val form = state.form
        val amountMinor = Money.parseToMinor(form.amount, form.currencyCode)?.takeIf { it > 0 }
        val errors = buildSet {
            if (amountMinor == null) add(QuickAddError.AMOUNT)
            if (form.kind == TransactionKind.TRANSFER) {
                if (form.accountId == null || form.toAccountId == null) {
                    add(QuickAddError.ACCOUNTS_MISSING)
                } else if (form.accountId == form.toAccountId) {
                    add(QuickAddError.ACCOUNTS_SAME)
                }
            }
        }
        if (errors.isNotEmpty() || amountMinor == null) {
            sheet.update { it.copy(errors = errors) }
            if (amountMinor == null) _events.trySend(QuickAddEvent.AmountMissing)
            return
        }
        sheet.update { it.copy(saving = true) }
        viewModelScope.launch {
            try {
                val pendingById = pendingFilesRepository.pending.value.associateBy { it.id }
                val files = state.receiptIds.mapNotNull(pendingById::get)
                val scanPdf = state.scanPdfId?.let(pendingById::get)
                val failures = mutableListOf<FileImportException>()
                var documentId = form.documentId
                if (files.isNotEmpty()) {
                    documentId = saveReceipt(form, amountMinor, state.suggestions.shop, files, scanPdf, failures)
                }
                // Paying more than the EMI pays back more: the interest followed from what was owed (D187).
                val interest = form.due?.emi?.interestMinor?.coerceAtMost(amountMinor)
                moneyRepository.saveTransaction(
                    MoneyTransaction(
                        id = form.id,
                        kind = form.kind,
                        amountMinor = amountMinor,
                        currencyCode = form.currencyCode,
                        date = form.date,
                        categoryId = form.categoryId.takeIf { form.kind != TransactionKind.TRANSFER },
                        accountId = form.accountId,
                        toAccountId = form.toAccountId.takeIf { form.kind == TransactionKind.TRANSFER },
                        personId = form.personId,
                        documentId = documentId,
                        note = form.note.trim().ifEmpty { null },
                        commitmentId = form.due?.ref?.takeIf { it.isCommitment }?.commitmentId,
                        dueDate = form.due?.ref?.dueDate,
                        principalMinor = interest?.let { amountMinor - it },
                        interestMinor = interest,
                        createdAt = form.createdAt,
                    ),
                )
                // The reminder of a bill just paid goes away; a budget this reaches is told now (D226).
                if (form.due != null) dueChecker.refresh() else budgetChecker.check()
                pendingFilesRepository.remove(files + listOfNotNull(scanPdf))
                val again = addAnother && !state.isEdit
                sheet.update {
                    if (again) {
                        // Kind, Paid with, date and person stay: the next one is usually alike.
                        it.copy(
                            form = QuickAddForm(
                                kind = form.kind,
                                currencyCode = form.currencyCode,
                                accountId = form.accountId,
                                toAccountId = form.toAccountId,
                                date = form.date,
                                personId = form.personId,
                            ),
                            errors = emptySet(),
                            receiptIds = emptyList(),
                            scanPdfId = null,
                            suggestions = ReceiptSuggestions(),
                        )
                    } else {
                        // Closing: nothing staged is left to drop.
                        it.copy(receiptIds = emptyList(), scanPdfId = null)
                    }
                }
                if (again) sheet.update { it.copy(categoryOrder = moneyRepository.mostUsedCategoryIds(form.kind)) }
                _events.send(QuickAddEvent.Saved(addAnother = again, failures = failures))
            } finally {
                sheet.update { it.copy(saving = false) }
            }
        }
    }

    /**
     * The receipt as a Bills document (D144) for the same person, titled after the note, shop or
     * category. Two or more photos become one PDF (the scanner's own when it made one).
     */
    private suspend fun saveReceipt(
        form: QuickAddForm,
        amountMinor: Long,
        shop: String?,
        files: List<PendingFile>,
        scanPdf: PendingFile?,
        failures: MutableList<FileImportException>,
    ): Long {
        val categoryName = form.categoryId?.let { id -> uiState.value.categories.firstOrNull { it.id == id }?.name }
        val subject = form.note.trim().ifEmpty { null } ?: shop ?: categoryName
        val title = receiptTitle(subject)
        val billsId = categoryRepository.getById(Category.BILLS_ID)?.id ?: Category.OTHER_ID
        val documentId = documentRepository.save(
            Document(
                title = title,
                categoryId = billsId,
                provider = shop,
                issueDate = form.date,
                amount = amountMinor,
                currency = form.currencyCode,
                personId = form.personId,
            ),
        )
        val images = files.filter { it.isImage }
        val others = files - images.toSet()
        failures += when {
            images.size >= 2 && scanPdf != null ->
                documentRepository.attachPendingFiles(documentId, listOf(scanPdf.copy(displayName = "$title.pdf"))).failures
            images.size >= 2 -> documentRepository.attachImagesAsPdf(documentId, images, "$title.pdf").failures
            else -> documentRepository.attachPendingFiles(documentId, images).failures
        }
        if (others.isNotEmpty()) failures += documentRepository.attachPendingFiles(documentId, others).failures
        return documentId
    }

    private fun receiptTitle(subject: String?): String =
        if (subject == null) context.getString(R.string.money_receipt_title_plain) else context.getString(R.string.money_receipt_title, subject)

    private companion object {
        const val KEY_CAPTURE_PATH = "quick_add_capture_path"
    }
}
